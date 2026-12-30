package com.example.ui.screens.data

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.ImportRecord
import com.example.domain.engine.CsvField
import com.example.domain.engine.CsvPlan
import com.example.domain.engine.CsvStatementEngine
import com.example.domain.engine.ImportRow
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.StitchDropdownField
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextStyles
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note
import com.example.ui.screens.salary.PageList

private fun signed(row: ImportRow, masked: Boolean) = if (masked) MoneyFormatter.formatPaise(row.paise, true) else (if (row.moneyIn) "+" else "−") + MoneyFormatter.formatPaise(row.paise)

@Composable
internal fun ImportOverviewPage(history: List<ImportRecord>, onPick: () -> Unit, onRestore: () -> Unit, onHistory: () -> Unit) = PageList("import_overview") {
    item { Lead("Checked before anything is added", "Import a statement", "Every row is read, compared with what you already have, and shown to you first. Rows that can't be read are listed, never dropped silently.") }
    item { StitchSectionHeader("What you can import"); StitchHairline() }
    item { StitchListRow("Bank or card statement (.csv)", supporting = "Most banks offer this under statement download", showBottomDivider = true, trailing = { StitchTag("Columns matched", good()) }) }
    item { LinkRow("OpenFinance backup (.ofbak, .pwbackup, .json)", "Opens Restore & recovery", "import_restore", onRestore) }
    item { MainButton("Choose a CSV file", "import_pick", onClick = onPick) }
    if (history.isNotEmpty()) item { LinkRow("Import history", "${plural(history.size, "import")}, latest ${DateUtils.formatShortDate(history.first().atMillis)}", "import_history", onHistory) }
}

@Composable
internal fun ImportFilePage(s: ImportState, targets: List<ImportTarget>, onPlan: (CsvPlan) -> Unit, onTarget: (ImportTarget) -> Unit, onPick: () -> Unit, onColumns: () -> Unit, onCheck: () -> Unit) = PageList("import_file_page") {
    val file = s.file
    val plan = s.plan
    if (file == null || plan == null) {
        item {
            if (s.busy) Lead("Reading", s.name) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else { Lead("This file can't be imported", s.name, s.error, MaterialTheme.colorScheme.error, Modifier.testTag("import_error")); MainButton("Choose another file", "import_again", onClick = onPick) }
        }
        return@PageList
    }
    item { Lead("File read", plural(file.rows.size, "row"), "${s.name} · ${size(s.bytes.toLong())}" + if (file.linesAbove > 0) " · ${plural(file.linesAbove, "line")} above the table skipped" else "") }
    item { StitchSectionHeader("How to read it"); StitchHairline() }
    item { LinkRow("Columns", CsvStatementEngine.missing(plan) ?: plan.columns.entries.sortedBy { it.key }.joinToString { "${it.key.label}: ${file.header.getOrNull(it.value)}" }, "import_columns", onColumns) }
    item {
        val now = System.currentTimeMillis()
        StitchDropdownField("Date format", CsvStatementEngine.DATE_PATTERNS.map { it to java.text.SimpleDateFormat(it, java.util.Locale.ENGLISH).format(now) + "  ($it)" }, plan.datePattern, { onPlan(plan.copy(datePattern = it)) }, testTag = "import_date")
        if (CsvStatementEngine.directionUnknown(file, plan)) {
            StitchDropdownField("The amounts are", listOf(false to "Money out", true to "Money in"), plan.plusIsIn, { onPlan(plan.copy(plusIsIn = it)) }, testTag = "import_direction")
            Note("The file doesn't say whether amounts went in or out.", Modifier.padding(top = 4.dp))
        }
        StitchDropdownField("Add to", targets.map { it to it.label }, s.target, { it?.let(onTarget) }, placeholder = "Choose the account of this statement", testTag = "import_target")
    }
    item { MainButton("Check ${plural(file.rows.size, "row")}", "import_check", enabled = s.target != null && CsvStatementEngine.missing(plan) == null, onClick = onCheck); QuietButton("Choose another file", "import_again", onPick) }
}

@Composable
internal fun ImportColumnsPage(s: ImportState, onPlan: (CsvPlan) -> Unit, onDone: () -> Unit) = PageList("import_columns_page") {
    val file = s.file ?: return@PageList
    val plan = s.plan ?: return@PageList
    item { StitchSectionHeader("Match the columns"); Note("Shown with an example from the file.", Modifier.padding(bottom = 8.dp)); StitchHairline() }
    items(CsvField.entries) { f ->
        val options = listOf<Pair<Int?, String>>(null to "Not in this file") + file.header.mapIndexed { i, h ->
            i to h.ifBlank { "Column ${i + 1}" } + (file.rows.firstNotNullOfOrNull { r -> r.cells.getOrNull(i)?.takeIf { it.isNotBlank() } }?.let { "  (${it.take(18)})" } ?: "")
        }
        StitchDropdownField(f.label, options, plan.columns[f], { i -> onPlan(plan.copy(columns = if (i == null) plan.columns - f else plan.columns.filterValues { it != i } + (f to i))) }, testTag = "column_${f.name}")
    }
    item {
        CsvStatementEngine.missing(plan)?.let { Note(it, Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.error) }
        MainButton("Done", "columns_done", enabled = CsvStatementEngine.missing(plan) == null, onClick = onDone)
    }
}

@Composable
internal fun ImportCheckPage(s: ImportState, masked: Boolean, go: (String) -> Unit) = PageList("import_check_page") {
    if (s.busy || s.rows.isEmpty()) { item { Lead("Checking", plural(s.file?.rows?.size ?: 0, "row")) { LinearProgressIndicator(Modifier.fillMaxWidth()) } }; return@PageList }
    val problems = s.problems
    val fresh = s.rows.filter { it.error == null && it.duplicate == null }
    item {
        Lead(if (problems.isEmpty()) "Every row can be read" else "${plural(problems.size, "row")} can't be read", "${fresh.size} new · ${plural(s.duplicates.size, "duplicate")}",
            "Nothing has been added yet.", if (problems.isEmpty()) good() else MaterialTheme.colorScheme.error)
    }
    if (fresh.isNotEmpty()) {
        item { StitchKeyValue("Period", "${DateUtils.formatShortDate(fresh.minOf { it.timestampMillis })} – ${DateUtils.formatShortDate(fresh.maxOf { it.timestampMillis })}") }
        item { StitchKeyValue("Money in", fresh.filter { it.moneyIn }.sumOf { it.paise }, masked) }
        item { StitchKeyValue("Money out", fresh.filter { !it.moneyIn }.sumOf { it.paise }, masked) }
    }
    if (problems.isNotEmpty()) {
        item { StitchSectionHeader("Not imported (${problems.size})"); StitchHairline() }
        items(problems, key = { "p${it.line}" }) { r -> StitchListRow("Line ${r.line}: ${r.error}", supporting = r.raw, showBottomDivider = true, titleStyle = StitchTextStyles.labelLg) }
    }
    if (fresh.isNotEmpty()) {
        item { StitchSectionHeader("First new rows"); StitchHairline() }
        items(fresh.take(5), key = { "n${it.line}" }) { r -> StitchListRow(r.merchant, supporting = DateUtils.formatShortDate(r.timestampMillis), showBottomDivider = true, trailing = { StitchTag(signed(r, masked), if (r.moneyIn) good() else MaterialTheme.colorScheme.onSurface) }) }
    }
    item {
        when {
            s.duplicates.isNotEmpty() -> MainButton("Review ${plural(s.duplicates.size, "duplicate")}", "check_next") { go("importDuplicates") }
            fresh.isNotEmpty() -> MainButton("Continue", "check_next") { go("importConfirm") }
            else -> Note("No row can be imported. Check the columns and the date format.", Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
internal fun ImportDuplicatesPage(s: ImportState, masked: Boolean, onWant: (Int, Boolean) -> Unit, onNext: () -> Unit) = PageList("import_duplicates_page") {
    item {
        Text("${plural(s.duplicates.size, "row")} already here", style = StitchTextStyles.titleMd)
        Note("Skipped unless you tick them. Two equal payments on one day count as two.", Modifier.padding(top = 4.dp, bottom = 12.dp)); StitchHairline()
    }
    items(s.duplicates, key = { it.line }) { r ->
        TickRow("${r.merchant} · ${DateUtils.formatShortDate(r.timestampMillis)}", "${r.duplicate!!.existing}\n${r.duplicate.reason}", r.line in s.wanted, "dup_${r.line}", trailing = signed(r, masked)) { onWant(r.line, it) }
    }
    item { MainButton("Continue with ${plural(s.chosen.size, "row")}", "duplicates_next", enabled = s.chosen.isNotEmpty(), onClick = onNext); if (s.chosen.isEmpty()) Note("Everything in this file is already in OpenFinance.", Modifier.padding(top = 12.dp)) }
}

@Composable
internal fun ImportConfirmPage(s: ImportState, masked: Boolean, onImport: () -> Unit, onCancel: () -> Unit) = PageList("import_confirm_page") {
    val review = s.target?.accountId == null && s.target?.cardId == null
    item { Lead("Existing records stay as they are", "Add ${plural(s.chosen.size, "transaction")}", if (review) "They wait in Activity for your review. Balances change when you confirm them." else "They go to ${s.target?.label}. You can undo this import later.") }
    item { StitchKeyValue("Money in", s.chosen.filter { it.moneyIn }.sumOf { it.paise }, masked) }
    item { StitchKeyValue("Money out", s.chosen.filter { !it.moneyIn }.sumOf { it.paise }, masked) }
    item { StitchKeyValue("Duplicates skipped", "${s.duplicates.count { it.line !in s.wanted }}") }
    item { StitchKeyValue("Rows that can't be read", "${s.problems.size}") }
    item {
        if (s.target?.accountId != null) Note("If you or your bank already confirmed this account's balance, entries from before that don't change it.", Modifier.padding(top = 12.dp))
        MainButton("Import ${plural(s.chosen.size, "row")}", "import_run", onClick = onImport); QuietButton("Cancel, add nothing", "import_cancel", onCancel)
    }
}

@Composable
internal fun ImportDonePage(s: ImportState, masked: Boolean, onDetails: () -> Unit, onDone: () -> Unit) = PageList("import_done_page") {
    val r = s.result
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when {
        r != null -> {
            item { Lead("Import complete", "${r.added} added", "To ${r.target}", good(), live) }
            item { StitchKeyValue("Duplicates skipped", "${r.duplicatesSkipped}") }
            item { StitchKeyValue("Rows that couldn't be read", "${r.problemCount}", if (r.problemCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
            s.balances?.let { (before, after) ->
                item { StitchKeyValue("Balance before", before, masked) }
                item { StitchKeyValue("Balance now", if (before == after && !masked) "${MoneyFormatter.formatPaise(after)}, unchanged" else MoneyFormatter.formatPaise(after, masked)) }
            }
            item { MainButton("Done", "import_done", onClick = onDone); QuietButton("Details and undo", "import_details", onDetails) }
        }
        s.busy -> item { Lead("Adding", plural(s.chosen.size, "row"), "All rows are added together, or none.", modifier = live) { LinearProgressIndicator(Modifier.fillMaxWidth()) } }
        else -> item { Lead("Nothing was added", "Import stopped", s.error, MaterialTheme.colorScheme.error, live); MainButton("Close", "import_done", onClick = onDone) }
    }
}

@Composable
internal fun ImportHistoryPage(history: List<ImportRecord>, go: (String) -> Unit) = PageList("import_history_page") {
    item { StitchHairline() }
    if (history.isEmpty()) item { StitchListRow("No imports yet", supporting = "Files you import appear here, with rows that couldn't be read.") }
    items(history, key = { it.batch }) { r ->
        StitchListRow(r.fileName, supporting = "${stamp(r.atMillis)} · ${r.target}" + if (r.problemCount > 0) " · ${plural(r.problemCount, "row")} not read" else "", onClick = { go("importRecord:${r.batch}") }, showBottomDivider = true, modifier = Modifier.testTag("import_row"), trailing = {
            when { r.undone -> StitchTag("Undone", MaterialTheme.colorScheme.onSurfaceVariant); else -> StitchTag("${r.added} added", good()) }
        })
    }
}

@Composable
internal fun ImportRecordPage(r: ImportRecord?, onUndo: (ImportRecord) -> Unit) {
    var asking by remember { mutableStateOf(false) }
    PageList("import_record_page") {
        if (r == null) { item { Note("This import is no longer in the list.") }; return@PageList }
        item { Lead(if (r.undone) "Undone" else "Imported", stamp(r.atMillis), r.fileName, if (r.undone) MaterialTheme.colorScheme.onSurfaceVariant else good()) }
        item { StitchKeyValue("Added to", r.target) }
        item { StitchKeyValue("Rows added", "${r.added}") }
        item { StitchKeyValue("Duplicates skipped", "${r.duplicatesSkipped}") }
        if (r.problems.isNotEmpty()) {
            item { StitchSectionHeader("Couldn't be read (${r.problemCount})"); StitchHairline() }
            items(r.problems) { p -> Column { Note(p, Modifier.padding(vertical = 10.dp)); StitchHairline() } }
        }
        if (!r.undone) item { QuietButton("Undo this import", "import_undo") { asking = true } }
    }
    if (asking && r != null) ConfirmDestructiveDialog("Undo this import?", "The ${plural(r.added, "entry", "entries")} it added are removed, including any changes you made to them. Everything else stays.", confirmLabel = "Undo import", onConfirm = { asking = false; onUndo(r) }, onDismiss = { asking = false })
}
