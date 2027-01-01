package com.example.ui.screens.data

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.data.local.DatabaseHealthStatus
import com.example.data.local.entity.BackupGroup
import com.example.data.local.entity.DeleteGroup
import com.example.data.local.entity.OpenFinanceBackupPayload
import com.example.data.preferences.UserPreferences
import com.example.platform.backup.BackupConfig
import com.example.platform.files.StorageUsage
import com.example.platform.files.StoredDocument
import com.example.platform.schedule.ScheduledTask
import com.example.ui.components.StitchFormField
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchProgressTrack
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTag
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note
import com.example.ui.screens.salary.PageList

@Composable
internal fun PersonalDataPage(u: StorageUsage?, prefs: UserPreferences, go: (String) -> Unit, removed: Int, onReadAgain: () -> Unit) = PageList("personal_page") {
    item {
        Lead("Kept on this phone", "Inspect, export or erase your records", "Every entry, document and setting is in OpenFinance's own storage. Backup files you saved elsewhere are never touched here.") {
            if (u != null) { StitchKeyValue("In total", size(u.total)); StitchKeyValue("Encrypted database", size(u.database)); StitchKeyValue("Temporary files", size(u.cache)) }
        }
    }
    item { StitchSectionHeader("Inspect and maintain"); StitchHairline() }
    item { LinkRow("Storage & data usage", u?.let { "${size(it.total)} used, ${size(it.free)} free" }, "personal_usage") { go("usage") } }
    item { LinkRow("Review stored information", "How many records of each kind", "personal_inventory") { go("inventory") } }
    item { LinkRow("Documents", u?.let { "${plural(it.payslips.size, "payslip")}, ${plural(it.receipts.size, "receipt")}" }, "personal_documents") { go("documents") } }
    item { LinkRow("Data & diagnostics", "Database check and what is collected", "personal_diagnostics") { go("diagnostics") } }
    item { LinkRow("Clear temporary files", u?.let { "Frees ${size(it.cache)} without deleting records" }, "personal_cache") { go("cache") } }
    item { LinkRow("Export or back up first", "Encrypted backup or readable files", "personal_export") { go("export") } }
    if (removed > 0) item { LinkRow("Removed entries", "Entries an old fault may have deleted", "personal_removed") { go("removed") } }
    if (prefs.ignoreMessagesUntilMillis > 0) item {
        StitchListRow("Older bank messages are skipped", supporting = "Up to ${stamp(prefs.ignoreMessagesUntilMillis)}, when you deleted what came from them.", onClick = onReadAgain, showBottomDivider = true, modifier = Modifier.testTag("read_again"),
            trailing = { StitchTag("Read again", MaterialTheme.colorScheme.primary) })
    }
    item { StitchSectionHeader("Permanent removal", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
    item { LinkRow("Delete financial records", "Choose kinds of records; settings stay", "personal_delete") { go("delete") } }
    item { LinkRow("Reset OpenFinance", "Erase everything and start again", "personal_reset") { go("reset") } }
}

@Composable
internal fun InventoryPage(d: OpenFinanceBackupPayload?, u: StorageUsage?, prefs: UserPreferences, onExport: () -> Unit, onBack: () -> Unit) = PageList("inventory_page") {
    if (d == null) { item { LinearProgressIndicator(Modifier.fillMaxWidth()) }; return@PageList }
    item { Lead("On-device inventory", "Everything saved in your vault", "Counted from the encrypted database just now. Deleted entries are not included. Nothing is copied to a server.") }
    fun <T> live(rows: List<T>, gone: (T) -> Boolean) = rows.count { !gone(it) }
    listOf(
        Triple("Transactions", "Income, expenses and transfers", live(d.transactions) { it.isDeleted }),
        Triple("Accounts, cards and loans", "Everything with a balance", live(d.accounts) { it.isDeleted } + live(d.creditCards) { it.isDeleted } + live(d.loans) { it.isDeleted }),
        Triple("Budgets, goals and bills", "Limits, targets and due dates", live(d.budgets) { it.isDeleted } + live(d.savingsGoals) { it.isDeleted } + live(d.recurringPayments) { it.isDeleted }),
        Triple("Salary, income and PF", "Salary records, payslip figures and contributions", live(d.salaryRecords) { it.isDeleted } + live(d.incomeSources) { it.isDeleted } + live(d.incomeEntries) { it.isDeleted } + live(d.payslipRecords) { it.isDeleted } + live(d.epfContributions) { it.isDeleted } + live(d.pfAccounts) { it.isDeleted }),
        Triple("Investments and IOUs", "Holdings, money lent and borrowed", live(d.investments) { it.isDeleted } + live(d.personDebts) { it.isDeleted }),
        Triple("Categories", "Built-in and your own", live(d.categories) { it.isDeleted }),
        Triple("Documents", "Payslip PDFs and receipts", (u?.payslips?.size ?: 0) + (u?.receipts?.size ?: 0))
    ).forEach { (title, note, count) -> item { StitchListRow(title, supporting = note, showBottomDivider = true, trailing = { StitchTag("$count", MaterialTheme.colorScheme.onSurface) }) } }
    item { StitchListRow("App lock", supporting = "The PIN is stored only as a scrambled check value", showBottomDivider = true, trailing = { StitchTag(if (prefs.hasAppPin) "On" else "Off", MaterialTheme.colorScheme.onSurface) }) }
    item { MainButton("Export a copy", "inventory_export", onClick = onExport); QuietButton("Back", "inventory_back", onBack) }
}

@Composable
internal fun StorageUsagePage(u: StorageUsage?, config: BackupConfig, contents: Contents?, go: (String) -> Unit) = PageList("usage_page") {
    if (u == null) { item { Lead("Storage", "Measuring…") { LinearProgressIndicator(Modifier.fillMaxWidth()) } }; return@PageList }
    item { Lead("Used by OpenFinance", size(u.total), "${size(u.free)} free on this phone") { StitchProgressTrack(u.total.toFloat() / (u.total + u.free).coerceAtLeast(1)) } }
    item { StitchSectionHeader("What takes the space"); StitchHairline() }
    listOf(
        Triple("Records", "${contents?.recordsIn(BackupGroup.entries) ?: 0} records, encrypted", u.database), Triple("Documents", "Payslips and receipts", u.documents), Triple("Backups in app storage", "Files in your own folders are not counted", u.backups),
        Triple("Statement data", "Read from connected email", u.mail), Triple("Settings", "Preferences and saved rules", u.settings), Triple("Temporary files", "Previews and downloads", u.cache)
    ).forEach { (title, note, bytes) -> item { StitchListRow(title, supporting = note, showBottomDivider = true, trailing = { StitchTag(size(bytes), MaterialTheme.colorScheme.onSurface) }) } }
    item { StitchSectionHeader("Manage", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
    item { LinkRow("Clear temporary files", size(u.cache), "usage_cache") { go("cache") } }
    item { LinkRow("Unused documents", if (u.leftovers.isEmpty()) "None" else "${plural(u.leftovers.size, "file")}, ${size(u.leftoverBytes)}", "usage_leftovers") { go("cleanup") } }
    item { LinkRow("Backup files", "${plural(config.history.size, "file")}, ${size(config.history.sumOf { it.sizeBytes })}", "usage_backups") { go("storage") } }
}

@Composable
internal fun DocumentsPage(u: StorageUsage?, go: (String) -> Unit) = PageList("documents_page") {
    if (u == null) { item { LinearProgressIndicator(Modifier.fillMaxWidth()) }; return@PageList }
    item { Lead("Documents in OpenFinance", size(u.documents), "${plural(u.payslips.size + u.receipts.size, "file")} linked to your records. They go into an encrypted backup, not into exports.") }
    fun section(title: String, rows: List<StoredDocument>, empty: String) {
        item { StitchSectionHeader(title); StitchHairline() }
        if (rows.isEmpty()) item { StitchListRow(empty, showBottomDivider = true) }
        items(rows) { StitchListRow(it.title, supporting = it.detail, showBottomDivider = true, trailing = { StitchTag(size(it.bytes), MaterialTheme.colorScheme.onSurfaceVariant) }) }
    }
    section("Payslips", u.payslips.map { it.copy(title = DateUtils.formatMonthLabel(it.title)) }, "No payslip files")
    if (u.driveSlips > 0) item { Note("${plural(u.driveSlips, "payslip")} from Google Drive ${if (u.driveSlips == 1) "is" else "are"} also kept for viewing offline.", Modifier.padding(top = 8.dp)) }
    section("Receipts", u.receipts, "No receipts")
    item { Note("Open a payslip in Salary & income and a receipt in its transaction.", Modifier.padding(top = 12.dp)) }
    item { StitchSectionHeader("Activity"); StitchHairline() }
    item { LinkRow("Import history", "Statements you imported", "documents_imports") { go("importHistory") } }
    item { LinkRow("Unused documents", if (u.leftovers.isEmpty()) "None" else size(u.leftoverBytes), "documents_leftovers") { go("cleanup") } }
}

@Composable
internal fun ClearCachePage(u: StorageUsage?, onClear: () -> Unit, onCancel: () -> Unit) = PageList("cache_page") {
    item { Lead("Safe cleanup", "Free ${size(u?.cache ?: 0)}", "Removes receipt previews and downloaded app updates. Records, documents and settings stay.") }
    item { MainButton("Clear temporary files", "cache_clear", enabled = (u?.cache ?: 0) > 0, onClick = onClear); QuietButton("Cancel", "cache_cancel", onCancel) }
}

@Composable
internal fun CleanupPage(u: StorageUsage?, onDelete: () -> Unit, onCancel: () -> Unit) = PageList("cleanup_page") {
    val files = u?.leftovers.orEmpty()
    item { Lead(if (files.isEmpty()) "Nothing to clean up" else "Unused files", size(u?.leftoverBytes ?: 0), "Payslips and receipts that no record points to, not even a deleted one, for more than a day.") }
    if (files.isNotEmpty()) {
        item { StitchSectionHeader("Files to remove"); StitchHairline() }
        items(files) { f -> StitchListRow(if (f.name.endsWith(".pdf")) "Payslip file" else "Receipt file", supporting = "From ${DateUtils.formatShortDate(f.lastModified())}", showBottomDivider = true, trailing = { StitchTag(size(f.length()), MaterialTheme.colorScheme.onSurfaceVariant) }) }
        item { MainButton("Remove ${plural(files.size, "file")}", "cleanup_delete", danger = true, onClick = onDelete) }
    }
    item { QuietButton("Back", "cleanup_cancel", onCancel) }
}

@Composable
internal fun DiagnosticsPage(health: DatabaseHealthStatus?, checking: Boolean, prefs: UserPreferences, contents: Contents?, u: StorageUsage?, onCheck: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val state = when (health) { null -> "Not checked yet"; is DatabaseHealthStatus.Healthy -> "Healthy"; is DatabaseHealthStatus.Corrupted -> "Damaged"; is DatabaseHealthStatus.Unavailable -> "Could not be opened" }
    PageList("diagnostics_page") {
        item { Lead("Nothing is collected", note = "OpenFinance has no analytics, no ads and no automatic crash reports. Nothing on this page leaves your phone unless you share it.") }
        item { StitchSectionHeader("Database"); StitchHairline() }
        item { StitchKeyValue("State", state, if (health == null || health is DatabaseHealthStatus.Healthy) good() else MaterialTheme.colorScheme.error) }
        if (health is DatabaseHealthStatus.Corrupted) item { Note("Make a backup now if you can, then restore an earlier one. ${health.details.take(3).joinToString(" ")}", Modifier.padding(top = 8.dp), MaterialTheme.colorScheme.error) }
        item { StitchKeyValue("Records", "${contents?.recordsIn(BackupGroup.entries) ?: 0}") }
        item { StitchKeyValue("Size", size(u?.database ?: 0)) }
        item { QuietButton(if (checking) "Checking…" else "Check the database", "diagnostics_check") { if (!checking) onCheck() } }
        item { StitchSectionHeader("Automatic tasks", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
        items(ScheduledTask.entries) { t -> StitchListRow(t.title, supporting = prefs.taskRuns[t.name]?.let { "${it.substringAfter('|')} · ${stamp(it.substringBefore('|').toLongOrNull() ?: 0)}" } ?: "Not run yet", showBottomDivider = true) }
        item {
            QuietButton(if (copied) "Copied" else "Copy a summary for support", "diagnostics_copy") {
                clipboard.setText(AnnotatedString("OpenFinance ${com.example.BuildConfig.VERSION_NAME} (${com.example.BuildConfig.VERSION_CODE}), Android ${android.os.Build.VERSION.SDK_INT}\nDatabase: $state\nRecords: ${contents?.recordsIn(BackupGroup.entries) ?: 0}, documents: ${contents?.documents ?: 0}\nStorage: ${size(u?.total ?: 0)} used, ${size(u?.free ?: 0)} free"))
                copied = true
            }
            Note("Version, counts and sizes only. No names, amounts or messages.", Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
internal fun DeleteRecordsPage(onContinue: (Set<DeleteGroup>) -> Unit, onBackup: () -> Unit) {
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    val forced = if (DeleteGroup.ACCOUNTS.name in picked) setOf(DeleteGroup.TRANSACTIONS) else emptySet()
    PageList("delete_page") {
        item { Lead("Selective removal", "Choose what to delete", "App lock, settings and backup files stay.", MaterialTheme.colorScheme.error) }
        items(DeleteGroup.entries) { g ->
            TickRow(g.title, g.detail, g.name in picked || g in forced, "delete_${g.name}", enabled = g !in forced) { on -> picked = ArrayList(if (on) picked + g.name else picked - g.name) }
        }
        item {
            MainButton("Continue", "delete_next", enabled = picked.isNotEmpty(), danger = true) { onContinue(picked.map(DeleteGroup::valueOf).toSet() + forced) }
            QuietButton("Create a backup first", "delete_backup", onBackup)
        }
    }
}

/** Nothing happens until [word] is typed. */
@Composable
internal fun TypedConfirmPage(word: String, title: String, lines: List<String>, action: String, busy: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    PageList("typed_confirm_page", Modifier.imePadding()) {
        item { Lead("Final check", title, "This can't be undone. Only a backup file can bring the records back.", MaterialTheme.colorScheme.error) }
        items(lines) { StitchListRow(it, showBottomDivider = true) }
        item {
            StitchFormField("Type $word to confirm", typed, { typed = it }, placeholder = word, testTag = "confirm_word", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false))
            MainButton(if (busy) "Deleting…" else action, "confirm_go", enabled = typed.trim() == word && !busy, danger = true, onClick = onConfirm)
            QuietButton("Cancel, keep everything", "confirm_keep", onCancel)
        }
    }
}

@Composable
internal fun DeletedPage(messagesSkipped: Boolean, go: (String) -> Unit, onDone: () -> Unit) = PageList("deleted_page") {
    item { Lead("Deleted", "The chosen records are gone", "They were removed from this phone, with their files and previews. Backup files you made earlier still hold them." + if (messagesSkipped) " Bank messages from before now are not read again." else "", good()) }
    item { MainButton("Done", "deleted_done", onClick = onDone); QuietButton("Restore from a backup", "deleted_restore") { go("restore") } }
}

@Composable
internal fun ResetPage(contents: Contents?, config: BackupConfig, onContinue: () -> Unit, onKeep: () -> Unit) = PageList("reset_page") {
    val inApp = config.history.count { it.place == "App storage" }
    item { Lead("Full reset", "Erase everything and start again", "Removes the database, documents, app lock, settings, saved keys and permissions. OpenFinance closes; open it again to start fresh.", MaterialTheme.colorScheme.error) }
    item { StitchListRow("${plural(contents?.recordsIn(BackupGroup.entries) ?: 0, "record")} and ${plural(contents?.documents ?: 0, "document")} are erased", showBottomDivider = true) }
    if (inApp > 0) item { StitchListRow("${plural(inApp, "backup")} in app storage ${if (inApp == 1) "is" else "are"} erased too", supporting = "Save a backup to a folder first if you want to keep one.", showBottomDivider = true) }
    item { StitchListRow("Backup files in your own folders and Drive stay", showBottomDivider = true) }
    item { MainButton("Continue to the final check", "reset_next", danger = true, onClick = onContinue); QuietButton("Keep my data", "reset_keep", onKeep) }
}
