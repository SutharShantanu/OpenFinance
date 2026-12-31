package com.example.ui.screens.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.security.OfbakArchiveManager
import com.example.core.util.DateUtils
import com.example.data.local.entity.BackupGroup
import com.example.platform.backup.BackupConfig
import com.example.platform.backup.BackupEntry
import com.example.platform.backup.BackupReminder
import com.example.platform.backup.BackupStage
import com.example.platform.backup.LocalBackups
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.StitchFigure
import com.example.ui.components.StitchFormField
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchProgressTrack
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchSwitchRow
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.largeText
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note
import com.example.ui.screens.salary.PageList
import com.example.ui.theme.LocalFinancialColors

internal fun size(bytes: Long) = LocalBackups.readableSize(bytes)
/** With the year: backups can be old. */
internal fun stamp(millis: Long) = "${DateUtils.formatShortDate(millis)}, ${DateUtils.formatDateTime(millis).substringAfter(", ")}"
internal fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

@Composable
internal fun good(): Color = LocalFinancialColors.current.income

/** The block at the top of a page: small label, large text, explanation. */
@Composable
internal fun Lead(label: String, title: String? = null, note: String? = null, labelColor: Color = MaterialTheme.colorScheme.primary, modifier: Modifier = Modifier, more: @Composable () -> Unit = {}) =
    StitchTonalBand(modifier) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = StitchTextStyles.labelMd, color = labelColor)
            title?.let { Text(it, style = StitchTextStyles.headlineLg) }
            note?.let { Note(it) }
            more()
        }
    }

@Composable
internal fun MainButton(text: String, tag: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) = StitchPillButton(
    text, onClick, Modifier.fillMaxWidth().padding(top = 12.dp).testTag(tag), enabled = enabled,
    containerColor = when { !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh; danger -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.primary },
    contentColor = when { !enabled -> MaterialTheme.colorScheme.onSurfaceVariant; danger -> MaterialTheme.colorScheme.onError; else -> MaterialTheme.colorScheme.onPrimary }
)

@Composable
internal fun QuietButton(text: String, tag: String, onClick: () -> Unit) = StitchPillButton(
    text, onClick, Modifier.fillMaxWidth().padding(top = 8.dp).testTag(tag), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface
)

/** One option of several, chosen with the whole row. */
@Composable
internal fun ChoiceRow(title: String, note: String, selected: Boolean, tag: String, enabled: Boolean = true, noteColor: Color = MaterialTheme.colorScheme.onSurfaceVariant, onClick: () -> Unit) = Column {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(tag).selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = StitchTextStyles.titleMd, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (note.isNotEmpty()) Note(note, color = noteColor)
        }
        RadioButton(selected = selected, onClick = null, enabled = enabled)
    }
    StitchHairline()
}

@Composable
internal fun TickRow(title: String, note: String, checked: Boolean, tag: String, enabled: Boolean = true, trailing: String? = null, onChange: (Boolean) -> Unit) = Column {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(tag).toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = StitchTextStyles.titleMd)
            Note(note)
        }
        trailing?.let { StitchTag(it, MaterialTheme.colorScheme.onSurfaceVariant) }
        Icon(if (checked) Icons.Filled.CheckCircle else Icons.Outlined.Circle, contentDescription = null, tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
    }
    StitchHairline()
}

@Composable
internal fun PasswordField(label: String, value: String, onChange: (String) -> Unit, visible: Boolean, tag: String) = StitchFormField(
    label, value, onChange, testTag = tag, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation()
)

@Composable
private fun state(entry: BackupEntry, missing: Boolean): Pair<String, Color> = when {
    missing -> "File missing" to MaterialTheme.colorScheme.error
    entry.problem != null && entry.verifiedAtMillis == null -> "Damaged" to MaterialTheme.colorScheme.error
    entry.problem != null -> "Check" to MaterialTheme.colorScheme.error
    else -> "Verified" to good()
}

private fun placeOf(config: BackupConfig, oneFile: Boolean = false) = when { oneFile -> "A file you choose"; config.folderUri != null -> config.folderName; else -> "App storage" }
private fun kind(entry: BackupEntry) = listOf(if (entry.automatic) "Automatic" else "Manual", entry.place, plural(entry.records, "record")).joinToString(" · ")

@Composable
private fun FolderLost(onFix: () -> Unit) = StitchListRow(
    "Folder access was withdrawn", supporting = "Backups can't be written there until you choose the folder again.", onClick = onFix, showBottomDivider = true,
    trailing = { StitchTag("Fix", MaterialTheme.colorScheme.error) }
)

@Composable
internal fun BackupOverviewPage(
    config: BackupConfig, contents: Contents?, folderOk: Boolean, go: (String) -> Unit, actions: DataActions, onUndo: () -> Unit, onForgetUndo: () -> Unit, onUndoStarted: () -> Unit
) {
    var undoing by remember { mutableStateOf(false) }
    val last = config.history.firstOrNull { it.verifiedAtMillis != null && it.id !in contents?.missing.orEmpty() }
    PageList("backup_overview") {
        item {
            Lead(
                if (last == null) "No backup on record" else "Last successful backup",
                if (last == null) "Keep a copy of your data" else stamp(last.createdAtMillis),
                if (last == null) "OpenFinance has no server copy. An encrypted file lets you bring your records back." else null
            ) {
                if (last != null) {
                    val facts = listOf("Size" to size(last.sizeBytes), "Records" to "${last.records}", "Place" to last.place)
                    StitchHairline()
                    if (largeText()) facts.forEach { StitchFigure(it.first, it.second) }
                    else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { facts.forEach { StitchFigure(it.first, it.second, Modifier.weight(1f)) } }
                }
                MainButton("Create backup now", "backup_create") { go("create") }
                if (last != null) QuietButton("Look inside the latest", "backup_latest") { go("backup:${last.id}") }
            }
        }
        if (!folderOk) item { FolderLost { go("destination") } }
        config.automaticProblem?.let { item { StitchListRow("The last automatic backup failed", supporting = it, onClick = { go("schedule") }, showBottomDivider = true, trailing = { StitchTag("Review", MaterialTheme.colorScheme.error) }) } }
        contents?.undoSince?.let { since ->
            item {
                StitchListRow("Undo the last restore", supporting = "Brings back this phone's data as it was on ${stamp(since)}.", onClick = { undoing = true }, showBottomDivider = true, modifier = Modifier.testTag("restore_undo"),
                    trailing = { StitchTag("Undo", MaterialTheme.colorScheme.primary) })
            }
        }
        contents?.let { c ->
            item {
                StitchSectionHeader("What a backup holds")
                Note(
                    BackupGroup.entries.filter { it in config.include && (c.records[it] ?: 0) > 0 }.joinToString(", ") { "${it.title} (${c.records[it]})" } +
                        if (BackupGroup.DOCUMENTS in config.include && c.documents > 0) " and ${plural(c.documents, "document")}." else ".",
                    Modifier.padding(bottom = 12.dp)
                )
            }
        }
        item { StitchSectionHeader("Tools"); StitchHairline() }
        item { LinkRow("Backup history", if (config.history.isEmpty()) "Nothing yet" else plural(config.history.size, "backup"), "backup_history") { go("history") } }
        item { LinkRow("Restore & recovery", "See what would change before anything does", "backup_restore") { go("restore") } }
        item { LinkRow("Scheduled backups", when (config.everyDays) { 0 -> "Off"; 7 -> "Weekly"; else -> "Monthly" }, "backup_schedule") { go("schedule") } }
        item { LinkRow("Backup storage", "${size(config.history.sumOf { it.sizeBytes })} in backup files", "backup_storage") { go("storage") } }
        item { LinkRow("Encryption", "Passphrase and what happens if you lose it", "backup_security") { go("security") } }
        item { LinkRow("Google Drive backup", "Encrypted copy of your records in your own Drive, without documents", "backup_drive", actions.openDrive) }
        item { LinkRow("Storage & personal data", "Space used, documents, cleanup and deletion", "data_personal") { go("personal") } }
        item { StitchSectionHeader("Move data in and out", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
        item { LinkRow("Data import", "Bank statement CSV, with checks before anything is added", "import_csv") { go("import") } }
        item { LinkRow("Data export", "CSV, JSON and PDF. Not encrypted", "data_export") { go("export") } }
        item { LinkRow("Financial reports", "Monthly, yearly and topic statements", "data_reports") { go("reports") } }
    }
    if (undoing) ConfirmDestructiveDialog("Undo the last restore?", "Everything goes back to how it was before the restore. Changes made since then are lost.", confirmLabel = "Undo restore", onConfirm = { undoing = false; onUndo(); onUndoStarted() }, onDismiss = { undoing = false })
}

@Composable
internal fun CreateBackupPage(config: BackupConfig, contents: Contents?, folderOk: Boolean, oneFile: Boolean, saved: Boolean, go: (String) -> Unit) = PageList("backup_create_page") {
    val needed = contents?.sizeOf(config.include)
    val short = needed != null && !oneFile && config.folderUri == null && contents.freeBytes < needed * 2
    item {
        Lead(
            "Estimated size", needed?.let { "About ${size(it)}" } ?: "Counting…",
            contents?.let { c -> plural(c.recordsIn(config.include), "record") + if (BackupGroup.DOCUMENTS in config.include) " and ${plural(c.documents, "document")}" else ", no documents" }
        )
    }
    item { StitchSectionHeader("Backup settings"); StitchHairline() }
    if (!folderOk && !oneFile) item { FolderLost { go("destination") } }
    item { LinkRow("Destination", placeOf(config, oneFile), "create_destination") { go("destination") } }
    item { LinkRow("Included data", if (config.include.size == BackupGroup.entries.size) "Everything" else "${config.include.size} of ${BackupGroup.entries.size} groups", "create_include") { go("include") } }
    item { LinkRow("Encryption", if (saved) "Passphrase saved on this phone" else "You choose a passphrase next", "create_security") { go("security") } }
    item {
        if (short) Note("Only ${size(contents!!.freeBytes)} free on this phone. Free some space or choose another place.", Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.error)
        MainButton("Continue", "create_continue", enabled = contents != null && !short && (folderOk || oneFile)) { go("password") }
        Note("The file is read back and checked before the backup counts as done.", Modifier.padding(top = 12.dp))
    }
}

@Composable
internal fun IncludePage(config: BackupConfig, contents: Contents?, onChange: (BackupGroup, Boolean) -> Unit, onDone: () -> Unit) = PageList("backup_include_page") {
    items(BackupGroup.entries) { g ->
        val count = when (g) {
            BackupGroup.DOCUMENTS -> contents?.let { "${plural(it.documents, "file")}, ${size(it.documentBytes)}" }
            BackupGroup.SETTINGS -> null
            else -> contents?.records?.get(g)?.let { plural(it, "record") }
        }
        TickRow(g.title, listOfNotNull(count, g.detail).joinToString(" · "), g in config.include, "include_${g.name}", enabled = g != BackupGroup.CORE) { onChange(g, it) }
    }
    item {
        if (listOf(BackupGroup.PLANS, BackupGroup.SALARY, BackupGroup.WEALTH).any { it !in config.include })
            Note("Without all records, this backup can be merged but can't replace everything.", Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.error)
        Note("PINs, passwords and API keys are never in a backup.", Modifier.padding(top = 12.dp))
        MainButton("Done", "include_done", onClick = onDone)
    }
}

@Composable
internal fun DestinationPage(
    config: BackupConfig, contents: Contents?, folderOk: Boolean, oneFile: Boolean, onApp: () -> Unit, onKeepFolder: () -> Unit, onFolder: () -> Unit, onFile: () -> Unit, onDone: () -> Unit
) = PageList("backup_destination_page") {
    item { Lead("You grant each folder", note = "OpenFinance can only reach the folder or file you pick in Android's file picker. It never asks for access to all your storage.") }
    item { StitchSectionHeader("Choose a place"); StitchHairline() }
    if (config.folderUri != null) item {
        ChoiceRow(config.folderName, if (folderOk) "Access granted · stays if you uninstall OpenFinance" else "Access withdrawn. Choose the folder again.", !oneFile && folderOk, "dest_folder", enabled = folderOk,
            noteColor = if (folderOk) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error, onClick = onKeepFolder)
    }
    item { ChoiceRow("App storage", "Deleted if you uninstall OpenFinance" + (contents?.let { " · ${size(it.freeBytes)} free" } ?: ""), !oneFile && config.folderUri == null, "dest_app", onClick = onApp) }
    item { ChoiceRow("Save as one file", "Pick a name and place each time, such as an SD card or cloud app", oneFile, "dest_file", onClick = onFile) }
    item {
        QuietButton(if (config.folderUri == null) "Choose a folder" else "Choose another folder", "dest_pick", onFolder)
        MainButton("Done", "dest_done", onClick = onDone)
        Note("Scheduled backups use the folder or app storage.", Modifier.padding(top = 12.dp))
    }
}

/** Passwords stay in memory: never in saved state, and gone when this page closes. */
@Composable
internal fun PasswordPage(saved: Boolean, onStart: (String?, Boolean) -> Unit) {
    var useSaved by remember(saved) { mutableStateOf(saved) }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var keep by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    PageList("backup_password_page", Modifier.imePadding()) {
        item { Lead("No password recovery", note = "Without this passphrase nobody can open the backup, and OpenFinance can't reset it. Keep it in a password manager or on paper.", labelColor = MaterialTheme.colorScheme.error) }
        if (saved) {
            item { ChoiceRow("Use the saved passphrase", "The one kept on this phone for automatic backups", useSaved, "password_saved") { useSaved = true } }
            item { ChoiceRow("Use another passphrase", "Only for this backup", !useSaved, "password_other") { useSaved = false } }
        }
        if (!useSaved) item {
            PasswordField("Backup passphrase", first, { first = it; error = null }, visible, "password_first")
            PasswordField("Repeat passphrase", second, { second = it; error = null }, visible, "password_second")
            StitchSwitchRow("Show passphrase", visible) { visible = it }
            StitchSwitchRow("Keep it on this phone for automatic and Drive backups", keep) { keep = it }
        }
        item {
            error?.let { Note(it, Modifier.padding(top = 8.dp).testTag("password_error").semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.colorScheme.error) }
            MainButton("Start encrypted backup", "password_start") {
                error = if (useSaved) null else passwordError(first, second)
                if (error == null) onStart(if (useSaved) null else first, keep)
            }
        }
    }
}

internal fun passwordError(first: String, second: String): String? = when {
    first.length < OfbakArchiveManager.MIN_PASSWORD_LENGTH -> "Use at least ${OfbakArchiveManager.MIN_PASSWORD_LENGTH} characters."
    first != second -> "The two passphrases are different."
    else -> null
}

@Composable
internal fun ProgressPage(state: CreateState, onCancel: () -> Unit, onRetry: () -> Unit, onDone: () -> Unit) = PageList("backup_progress_page") {
    val done = state.result
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when {
        done != null -> {
            item { Lead("Backup saved and checked", "${done.records} of ${done.records} records", "The file was read back, opened with your passphrase and compared with what was saved.", good(), live) }
            item { StitchSectionHeader("Checks"); StitchHairline() }
            item { StitchKeyValue("File matches what was written (SHA-256)", "Matched", good()) }
            item { StitchKeyValue("Opens with your passphrase", "Yes", good()) }
            item { StitchKeyValue("Documents in the file", "${done.documents}") }
            item { StitchKeyValue("Saved in", done.place) }
            item { StitchKeyValue("Size", size(done.sizeBytes)) }
            done.problem?.let { item { Note(it, Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.error) } }
            item { MainButton("Done", "progress_done", onClick = onDone) }
        }
        state.stage != null -> {
            val at = state.stage.ordinal
            item { Lead("Step ${at + 1} of ${BackupStage.entries.size}", state.stage.label, "Keep OpenFinance open until this is done.", modifier = live) { StitchProgressTrack((at + 0.5f) / BackupStage.entries.size) } }
            item { StitchSectionHeader("Stages"); StitchHairline() }
            items(BackupStage.entries) { s ->
                StitchKeyValue("${s.ordinal + 1}. ${s.label}", when { s.ordinal < at -> "Done"; s.ordinal == at -> "Now"; else -> "Waiting" }, if (s.ordinal <= at) good() else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item { QuietButton("Cancel", "progress_cancel", onCancel) }
        }
        else -> {
            item { Lead("Not saved", "No backup was made", state.error, MaterialTheme.colorScheme.error, live.testTag("progress_error")) }
            item { MainButton("Try again", "progress_retry", onClick = onRetry); QuietButton("Close", "progress_close", onDone) }
        }
    }
}

@Composable
internal fun HistoryPage(config: BackupConfig, contents: Contents?, go: (String) -> Unit) = PageList("backup_history_page") {
    item {
        Text("${plural(config.history.size, "backup")} · ${size(config.history.sumOf { it.sizeBytes })}", style = StitchTextStyles.labelMd)
        Note("Backups made on this phone. Tap one to check it or look inside.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        StitchHairline()
    }
    if (config.history.isEmpty()) item { StitchListRow("Nothing here yet", supporting = "Backups you create appear here with their check result.") }
    items(config.history, key = { it.id }) { e ->
        val (label, color) = state(e, e.id in contents?.missing.orEmpty())
        StitchListRow(stamp(e.createdAtMillis), supporting = kind(e), onClick = { go("backup:${e.id}") }, showBottomDivider = true, modifier = Modifier.testTag("backup_row"), trailing = {
            Column(horizontalAlignment = Alignment.End) { StitchTag(size(e.sizeBytes), MaterialTheme.colorScheme.onSurfaceVariant); StitchTag(label, color) }
        })
    }
    if (config.history.isNotEmpty()) item { QuietButton("Delete old files", "history_manage") { go("files") } }
}

@Composable
internal fun BackupDetailsPage(entry: BackupEntry?, contents: Contents?, saved: Boolean, checking: Boolean, onVerify: (String?) -> Unit, onRestore: () -> Unit, onDelete: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    PageList("backup_details_page", Modifier.imePadding()) {
        if (entry == null) { item { Note("This backup is no longer in the list.") }; return@PageList }
        val missing = entry.id in contents?.missing.orEmpty()
        item {
            val (label, color) = state(entry, missing)
            Lead(label, stamp(entry.createdAtMillis), entry.name, color)
        }
        entry.problem?.let { item { Note(it, Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.error) } }
        if (missing) item { Note("The file was moved or deleted, or its folder is no longer shared with OpenFinance.", Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.error) }
        item { StitchSectionHeader("What's in it"); StitchHairline() }
        item { StitchKeyValue("Records", "${entry.records}") }
        item { StitchKeyValue("Documents", "${entry.documents}") }
        if (entry.leftOut.isNotEmpty()) item { StitchKeyValue("Left out", entry.leftOut.joinToString { it.title }) }
        item { StitchKeyValue("Size", size(entry.sizeBytes)) }
        item { StitchKeyValue("Place", entry.place) }
        item { StitchKeyValue("Encryption", "AES-256, your passphrase") }
        item { StitchKeyValue("Last checked", entry.verifiedAtMillis?.let(::stamp) ?: "Never") }
        if (!missing) item {
            if (asking) {
                PasswordField("Passphrase of this backup", typed, { typed = it }, false, "verify_password")
                MainButton("Check now", "verify_go", enabled = typed.isNotEmpty() && !checking) { onVerify(typed); typed = ""; asking = false }
                if (saved) QuietButton("Use the saved passphrase", "verify_saved") { onVerify(null); asking = false }
            } else {
                MainButton("See what a restore would change", "backup_preview", onClick = onRestore)
                QuietButton(if (checking) "Checking…" else "Check the file", "backup_verify") { if (!checking) asking = true }
            }
        }
        item { QuietButton(if (missing) "Remove from the list" else "Delete this backup", "backup_delete") { deleting = true } }
    }
    if (deleting && entry != null) ConfirmDestructiveDialog("Delete this backup file?", "${entry.name} is deleted. Your records in OpenFinance stay as they are.", onConfirm = { deleting = false; onDelete() }, onDismiss = { deleting = false })
}

@Composable
internal fun ManageFilesPage(config: BackupConfig, contents: Contents?, onDelete: (List<BackupEntry>) -> Unit) {
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    var confirming by remember { mutableStateOf(false) }
    val chosen = config.history.filter { it.id in picked }
    val newest = config.history.firstOrNull { it.problem == null && it.id !in contents?.missing.orEmpty() }
    PageList("backup_files_page") {
        item { Lead("Your records are safe", note = "This deletes backup files only. Accounts, transactions and payslips in OpenFinance stay.") }
        item { StitchSectionHeader(if (chosen.isEmpty()) "Backup files" else "${chosen.size} selected · ${size(chosen.sumOf { it.sizeBytes })}"); StitchHairline() }
        if (config.history.isEmpty()) item { StitchListRow("No backup files") }
        items(config.history, key = { it.id }) { e ->
            TickRow(stamp(e.createdAtMillis), if (e == newest) "Newest good backup · keep it" else kind(e), e.id in picked, "file_row", trailing = size(e.sizeBytes)) { on ->
                picked = ArrayList(if (on) picked + e.id else picked - e.id)
            }
        }
        item { MainButton(if (chosen.isEmpty()) "Select files to delete" else "Delete ${plural(chosen.size, "file")}", "files_delete", enabled = chosen.isNotEmpty(), danger = true) { confirming = true } }
    }
    if (confirming) ConfirmDestructiveDialog(
        "Delete ${plural(chosen.size, "backup file")}?",
        if (chosen.contains(newest)) "This includes your newest good backup. Deleted files can't be brought back." else "Deleted files can't be brought back. Your records stay.",
        onConfirm = { confirming = false; onDelete(chosen); picked = arrayListOf() }, onDismiss = { confirming = false }
    )
}

@Composable
internal fun BackupStoragePage(config: BackupConfig, contents: Contents?, folderOk: Boolean, go: (String) -> Unit) = PageList("backup_storage_page") {
    item { Lead("Backup files", size(config.history.sumOf { it.sizeBytes }), "New backups go to: ${placeOf(config)}") }
    if (!folderOk) item { FolderLost { go("destination") } }
    item { StitchSectionHeader("Details"); StitchHairline() }
    item { StitchKeyValue("Files on record", "${config.history.size}") }
    item { StitchKeyValue("Automatic files kept", "Newest ${LocalBackups.KEEP_AUTOMATIC}") }
    item { StitchKeyValue("Manual files", "Kept until you delete them") }
    contents?.let { c ->
        item { StitchKeyValue("Free on this phone", size(c.freeBytes)) }
        item { StitchKeyValue("Documents in OpenFinance", "${c.documents} · ${size(c.documentBytes)}") }
    }
    items(config.history, key = { it.id }) { e ->
        StitchListRow(e.name, supporting = "${DateUtils.formatShortDate(e.createdAtMillis)} · ${e.place}", showBottomDivider = true, onClick = { go("backup:${e.id}") }, trailing = { StitchTag(size(e.sizeBytes), MaterialTheme.colorScheme.onSurfaceVariant) })
    }
    item { MainButton("Manage backup files", "storage_manage") { go("files") }; QuietButton("Change where backups go", "storage_place") { go("destination") } }
}

@Composable
internal fun BackupPreferencesPage(config: BackupConfig, contents: Contents?, folderOk: Boolean, go: (String) -> Unit) = PageList("backup_preferences_page") {
    item { StitchSectionHeader("Configuration"); StitchHairline() }
    item { LinkRow("Scheduled backups", when (config.everyDays) { 0 -> "Off"; 7 -> "Weekly"; else -> "Monthly" }, "prefs_schedule") { go("schedule") } }
    item { LinkRow("Storage location", placeOf(config) + if (folderOk) "" else " · access withdrawn", "prefs_destination") { go("destination") } }
    item { LinkRow("Included data", if (config.include.size == BackupGroup.entries.size) "Everything" + (contents?.let { " · about ${size(it.sizeOf(config.include))}" } ?: "") else "${config.include.size} of ${BackupGroup.entries.size} groups", "prefs_include") { go("include") } }
    item { LinkRow("Backup reminders", reminderLabel(config), "prefs_reminders") { go("reminders") } }
    item { StitchSectionHeader("Protection", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
    item { LinkRow("Encryption & passphrase", "Needed to open every .ofbak file", "prefs_security") { go("security") } }
}

private fun reminderLabel(c: BackupConfig) = listOfNotNull("Every ${c.remindEveryDays} days".takeIf { c.remindEveryDays > 0 }, "after new entries".takeIf { c.remindAfterEntries }, "after payslips".takeIf { c.remindAfterPayslips })
    .joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "Off" }

@Composable
internal fun RemindersPage(config: BackupConfig, onChange: ((BackupConfig) -> BackupConfig) -> Unit) = PageList("backup_reminders_page") {
    item { StitchSectionHeader("Remind me when overdue"); StitchHairline() }
    items(listOf(7, 14, 30, 0)) { days -> ChoiceRow(if (days == 0) "Off" else "Every $days days", if (days == 0) "" else "Counted from the last good backup", config.remindEveryDays == days, "remind_$days") { onChange { it.copy(remindEveryDays = days) } } }
    item { StitchSectionHeader("Smart prompts", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
    item { TickRow("After ${BackupReminder.ENTRIES} new entries", "Since the last good backup", config.remindAfterEntries, "remind_entries") { on -> onChange { it.copy(remindAfterEntries = on) } } }
    item { TickRow("After adding payslips", "So new PDF files are covered too", config.remindAfterPayslips, "remind_payslips") { on -> onChange { it.copy(remindAfterPayslips = on) } } }
    item { Note("Shown on Home, and as a notification at most once a week if you allow notifications. A reminder never makes a backup by itself; Scheduled backups do.", Modifier.padding(top = 12.dp)) }
}

@Composable
internal fun SchedulePage(config: BackupConfig, saved: Boolean, onCadence: (Int) -> Unit, onSetPassphrase: () -> Unit) = PageList("backup_schedule_page") {
    item { Lead("Android decides the exact time", note = "OpenFinance checks once a day, around the time set in Automatic sync. Battery saver or force-stopping the app can delay a backup.") }
    config.automaticProblem?.let { item { Note("Last attempt failed: $it", Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.error) } }
    if (!saved) item {
        StitchListRow("Save a passphrase first", supporting = "Automatic backups need one of at least ${OfbakArchiveManager.MIN_PASSWORD_LENGTH} characters kept on this phone.", onClick = onSetPassphrase, showBottomDivider = true, modifier = Modifier.testTag("schedule_passphrase"),
            trailing = { StitchTag("Set", MaterialTheme.colorScheme.primary) })
    }
    item { StitchSectionHeader("How often"); StitchHairline() }
    listOf(Triple(7, "Weekly", "When the newest backup is a week old"), Triple(30, "Monthly", "When the newest backup is 30 days old"), Triple(0, "Only when I ask", "No automatic backups")).forEach { (days, title, note) ->
        item { ChoiceRow(title, note, config.everyDays == days, "cadence_$days", enabled = days == 0 || saved) { onCadence(days) } }
    }
    item { Note("Automatic files go to ${placeOf(config)}. The newest ${LocalBackups.KEEP_AUTOMATIC} are kept.", Modifier.padding(top = 12.dp)) }
}

@Composable
internal fun BackupSecurityPage(saved: Boolean, onRecovery: () -> Unit, onSave: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    PageList("backup_security_page", Modifier.imePadding()) {
        item { Lead("Only you can open your backups", note = "OpenFinance has no account server, so it can't reset a forgotten passphrase or open a file for you.") }
        item { StitchSectionHeader("Passphrase"); StitchHairline() }
        item {
            StitchListRow("Saved passphrase", supporting = if (saved) "Encrypted on this phone. Used for automatic and Drive backups." else "None saved. You type one for each backup.", showBottomDivider = true, onClick = { editing = true }, modifier = Modifier.testTag("security_edit"),
                trailing = { StitchTag(if (saved) "Change" else "Set", MaterialTheme.colorScheme.primary) })
        }
        if (editing) item {
            PasswordField("New passphrase", first, { first = it; error = null }, false, "security_first")
            PasswordField("Repeat passphrase", second, { second = it; error = null }, false, "security_second")
            error?.let { Note(it, Modifier.padding(top = 8.dp), MaterialTheme.colorScheme.error) }
            Note("Older files keep the passphrase they were made with.", Modifier.padding(top = 8.dp))
            MainButton("Save passphrase", "security_save") {
                error = passwordError(first, second)
                if (error == null) { onSave(first); first = ""; second = ""; editing = false }
            }
        }
        item { LinkRow("If you lose the passphrase", "What can and can't be done", "security_recovery", onRecovery) }
        item { StitchSectionHeader("Good to know", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
        item { StitchListRow("Keep a copy off this phone", supporting = "App storage is deleted when you uninstall OpenFinance or lose the phone.", showBottomDivider = true) }
        item { StitchListRow("Test it once", supporting = "Open a backup's details and check the file with your passphrase.", showBottomDivider = true) }
        item { StitchListRow("What is never in a backup", supporting = "PINs, passwords, sign-ins and API keys.", showBottomDivider = true) }
        item { StitchListRow("How files are protected", supporting = "AES-256-GCM with a key made from your passphrase in 600,000 steps.", showBottomDivider = true) }
    }
}

/** What a lost backup passphrase means, and how to avoid it. */
@Composable
internal fun RecoveryInfoPage(config: BackupConfig, onVerify: (String) -> Unit, onChange: () -> Unit) = PageList("recovery_info_page") {
    item { Lead("No password reset", "Lost backup passphrases can't be recovered", "OpenFinance never uploads your passphrase or records. Without the passphrase a backup file stays closed for good, for you and for everyone else.", LocalFinancialColors.current.warning) }
    item { StitchSectionHeader("Before it happens", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
    item { com.example.ui.screens.guide.FactRow("Keep the passphrase in two places", "A password manager, and paper stored away from your phone.", icon = Icons.Outlined.Key) }
    item { com.example.ui.screens.guide.FactRow("Keep a copy off this phone", "Copy your latest .ofbak file to a computer, a USB drive or your own cloud folder.", icon = Icons.Outlined.FolderCopy) }
    item { com.example.ui.screens.guide.FactRow("Check that it opens", "Do it now and then, and each time you change the passphrase.", icon = Icons.Outlined.VerifiedUser) }
    item { com.example.ui.screens.guide.FactRow("If it is already lost", "Your records on this phone are not affected. Choose a new passphrase and make a new backup.") }
    val last = config.history.firstOrNull { it.verifiedAtMillis != null }
    item { if (last != null) MainButton("Verify latest backup", "recovery_verify") { onVerify(last.id) } else Note("There is no backup to verify yet.", Modifier.padding(top = 12.dp)); QuietButton("Change the passphrase", "recovery_change", onChange) }
}
