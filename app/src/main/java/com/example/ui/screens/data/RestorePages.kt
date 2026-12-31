package com.example.ui.screens.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.core.util.MoneyFormatter
import com.example.platform.backup.BackupConfig
import com.example.platform.backup.BackupEntry
import com.example.platform.backup.DifferenceKind
import com.example.platform.backup.RecordDifference
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.StitchChoiceTile
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextStyles
import com.example.ui.screens.salary.Note
import com.example.ui.screens.salary.PageList

@Composable
internal fun RestoreOverviewPage(contents: Contents?, go: (String) -> Unit, onUndo: () -> Unit, onUndoStarted: () -> Unit) {
    var undoing by remember { mutableStateOf(false) }
    PageList("restore_overview_page") {
        item { Lead("Look before anything changes", "Safe recovery", "You see exactly what a backup would change, and this phone's data is saved first so you can undo it.") }
        item { StitchSectionHeader("Two ways to restore"); StitchHairline() }
        item { StitchListRow("Merge", supporting = "Adds what is missing here. Where both have a record, the newer one stays unless you choose.", showBottomDivider = true) }
        item { StitchListRow("Replace", supporting = "This phone's records become exactly those in the backup.", showBottomDivider = true) }
        item { MainButton("Choose a backup", "restore_choose") { go("select") } }
        if (contents?.undoSince != null) item { QuietButton("Undo the last restore", "restore_undo") { undoing = true } }
    }
    if (undoing) ConfirmDestructiveDialog("Undo the last restore?", "Everything goes back to how it was before the restore. Changes made since then are lost.", confirmLabel = "Undo restore", onConfirm = { undoing = false; onUndo(); onUndoStarted() }, onDismiss = { undoing = false })
}

@Composable
internal fun SelectBackupPage(config: BackupConfig, contents: Contents?, onChoose: (BackupEntry) -> Unit, onBrowse: () -> Unit) = PageList("restore_select_page") {
    val there = config.history.filter { it.id !in contents?.missing.orEmpty() }
    item { StitchSectionHeader("Backups made on this phone"); StitchHairline() }
    if (there.isEmpty()) item { StitchListRow("None found", supporting = "Choose a file from another phone, an SD card or a cloud app.", showBottomDivider = true) }
    items(there, key = { it.id }) { e ->
        StitchListRow(stamp(e.createdAtMillis), supporting = "${e.place} · ${plural(e.records, "record")}", onClick = { onChoose(e) }, showBottomDivider = true, modifier = Modifier.testTag("select_row"),
            trailing = { StitchTag(size(e.sizeBytes), MaterialTheme.colorScheme.onSurfaceVariant) })
    }
    item {
        QuietButton("Browse for a file", "select_browse", onBrowse)
        Note("Opens .ofbak, .pwbackup and OpenFinance JSON files. Google Drive backups are restored from Security & Backups.", Modifier.padding(top = 12.dp))
    }
}

@Composable
internal fun UnlockPage(state: RestoreState, onUnlock: (String?) -> Unit, onBrowse: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    PageList("restore_unlock_page", Modifier.imePadding()) {
        item { Lead(if (state.locked) "Encrypted backup" else "Backup file", note = if (state.locked) "Enter its passphrase to look inside. Nothing is changed yet." else null) { Text(state.name, style = StitchTextStyles.titleMd) } }
        if (state.locked) item {
            PasswordField("Passphrase", password, { password = it }, visible, "unlock_password")
            com.example.ui.components.StitchSwitchRow("Show passphrase", visible) { visible = it }
        }
        state.error?.let { item { Note(it, Modifier.padding(top = 8.dp).testTag("unlock_error").semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.colorScheme.error) } }
        if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp)); Note("Opening and comparing…", Modifier.padding(top = 8.dp)) }
        else item {
            if (state.locked) MainButton("Unlock and compare", "unlock_go", enabled = password.isNotEmpty()) { onUnlock(password) }
            QuietButton("Choose another file", "unlock_browse", onBrowse)
            if (state.locked) Note("Forgot it? OpenFinance can't recover a passphrase. Try another backup.", Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
internal fun RestorePreviewPage(state: RestoreState, onReplace: (Boolean) -> Unit, go: (String) -> Unit) = PageList("restore_preview_page") {
    val o = state.opened ?: return@PageList
    val fresh = o.count(DifferenceKind.ONLY_IN_BACKUP)
    val extra = o.count(DifferenceKind.ONLY_ON_PHONE)
    val conflicts = o.conflicts.size
    val changing = fresh + conflicts + if (state.replace) extra else 0
    item { Lead("Nothing has changed yet", if (changing == 0) "No differences to restore" else "${plural(changing, "record")} ${if (changing == 1) "differs" else "differ"}", "Backup of ${stamp(o.createdAtMillis)}, compared with this phone now.") }
    item { StitchSectionHeader("How to restore"); StitchHairline() }
    item { ChoiceRow("Merge", "Add what is missing, keep the rest", !state.replace, "restore_merge") { onReplace(false) } }
    item {
        ChoiceRow("Replace", if (o.canReplace) "Make this phone match the backup exactly" else "Not possible: this backup leaves out ${o.payload.leftOut.joinToString { it.title.lowercase() }}", state.replace, "restore_replace", enabled = o.canReplace) { onReplace(true) }
    }
    item { StitchSectionHeader("What will change"); StitchHairline() }
    item { StitchKeyValue("Same in both", "${o.count(DifferenceKind.SAME)}") }
    item { StitchKeyValue("Only in the backup", if (fresh == 0) "0" else "$fresh added", if (fresh > 0) good() else MaterialTheme.colorScheme.onSurface) }
    item { StitchKeyValue("Only on this phone", if (state.replace) "$extra removed" else "$extra kept", if (state.replace && extra > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
    item { StitchKeyValue("Changed in both", if (state.replace) "$conflicts set to the backup" else "$conflicts to review") }
    item { StitchKeyValue("Documents in the backup", "${o.payload.attachments.size}") }
    item { StitchSectionHeader("In the backup"); StitchHairline() }
    items(o.differences.groupBy { it.type }.toList()) { (type, rows) ->
        val differ = rows.count { it.kind != DifferenceKind.SAME }
        StitchKeyValue(type, "${rows.count { it.kind != DifferenceKind.ONLY_ON_PHONE }}" + if (differ > 0) " · $differ differ" else "")
    }
    item {
        if (!state.replace && conflicts > 0) MainButton("Review ${plural(conflicts, "change")}", "preview_next") { go("conflicts") }
        else MainButton("Continue", "preview_next") { go("confirm") }
    }
}

@Composable
internal fun ConflictsPage(state: RestoreState, onChoose: (RecordDifference, Boolean) -> Unit, onNext: () -> Unit) = PageList("restore_conflicts_page") {
    val rows = state.opened?.conflicts.orEmpty()
    item {
        Text("${plural(rows.size, "record")} changed in both places", style = StitchTextStyles.titleMd)
        Note("The newer version is chosen for you. Change it where you know better.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        StitchHairline()
    }
    items(rows, key = { it.type + it.id }) { d ->
        val backup = state.usesBackup(d)
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(d.title, style = StitchTextStyles.titleMd)
            Note("${d.type} · ${if (d.kind == DifferenceKind.PHONE_NEWER) "newer on this phone" else "newer in the backup"}")
            Note("This phone: ${d.phone}")
            Note("Backup: ${d.backup}")
            if (d.phone == d.backup) Note("They differ in details not shown here.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StitchChoiceTile("Keep this phone's", !backup, { onChoose(d, false) }, Modifier.weight(1f).testTag("keep_${d.id}"))
                StitchChoiceTile("Use the backup's", backup, { onChoose(d, true) }, Modifier.weight(1f).testTag("use_${d.id}"))
            }
        }
        StitchHairline()
    }
    item { MainButton("Continue", "conflicts_next", onClick = onNext) }
}

@Composable
internal fun ConfirmRestorePage(state: RestoreState, masked: Boolean, onOpen: () -> Unit, onRestore: () -> Unit, onCancel: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { onOpen() }
    val o = state.opened ?: return
    // Nothing to tap until the whole plan is there: a section arriving late would move the buttons under a finger.
    if (state.balances == null) { PageList("restore_confirm_wait") { item { Lead("Final plan", "Working out the result") { LinearProgressIndicator(Modifier.fillMaxWidth()) } } }; return }
    PageList("restore_confirm_page") {
    val extra = o.count(DifferenceKind.ONLY_ON_PHONE)
    val used = if (state.replace) o.conflicts.size else o.conflicts.count(state::usesBackup)
    item { Lead("This phone's data is saved first", note = "An encrypted safety copy of everything here is made before the restore. You can go back to it from Backup & data.") }
    item { StitchSectionHeader("Final plan"); StitchHairline() }
    item { StitchKeyValue("Way", if (state.replace) "Replace everything" else "Merge") }
    item { StitchKeyValue("Added", "${o.count(DifferenceKind.ONLY_IN_BACKUP)}") }
    item { StitchKeyValue("Set to the backup's version", "$used") }
    item { StitchKeyValue("Kept as on this phone", "${o.conflicts.size - used + o.count(DifferenceKind.SAME) + if (state.replace) 0 else extra}") }
    if (state.replace) item { StitchKeyValue("Removed from this phone", "$extra", if (extra > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
    state.balances.takeIf { it.isNotEmpty() }?.let { changed ->
        item { StitchSectionHeader("Balances that change"); StitchHairline() }
        items(changed) { (name, before, after) -> StitchKeyValue(name, "${MoneyFormatter.formatPaise(before, masked)} to ${MoneyFormatter.formatPaise(after, masked)}") }
        item { Note("If one looks wrong, go back and keep this phone's version of that account.", Modifier.padding(top = 8.dp)) }
    }
    item {
        if (state.replace) Note("Detected payments still waiting for your review are cleared too, and undo doesn't bring those back.", Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.error)
        MainButton(if (state.replace) "Replace everything" else "Merge now", "confirm_restore", danger = state.replace, onClick = onRestore)
        QuietButton("Cancel, change nothing", "confirm_cancel", onCancel)
    }
    }
}

@Composable
internal fun RestoringPage(state: RestoreState, onDone: () -> Unit) = PageList("restore_result_page") {
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    val r = state.result
    when {
        r != null -> {
            item {
                Lead(
                    when { state.name.isEmpty() -> "Back to how it was before the restore"; r.summary.replaced -> "Every record and balance matches the backup"; else -> "Merged" },
                    "${plural(r.summary.addedOrUpdated, "record")} restored",
                    if (r.summary.replaced) "Records and account balances were compared with the ${if (state.name.isEmpty()) "safety copy" else "backup"} before anything was saved." else "${r.summary.skippedOlder} were already here or newer on this phone.", good(), live
                )
            }
            item { StitchKeyValue("Documents restored", "${r.documents}") }
            if (r.documentsFailed > 0) item { StitchKeyValue("Documents that failed", "${r.documentsFailed}", MaterialTheme.colorScheme.error) }
            item { MainButton("Done", "restore_done", onClick = onDone) }
        }
        state.restoring -> item { Lead("Don't close OpenFinance", "Restoring and checking", "First a safety copy, then the records and balances are written and compared together. If anything is off, nothing changes.", modifier = live) { LinearProgressIndicator(Modifier.fillMaxWidth()) } }
        else -> {
            item { Lead("Not restored", "Your data is as it was", state.error, MaterialTheme.colorScheme.error, live.testTag("restore_error")) }
            item { MainButton("Close", "restore_close", onClick = onDone) }
        }
    }
}
