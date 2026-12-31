package com.example.ui.screens.data

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.ExportKind
import com.example.domain.engine.FinancialYear
import com.example.domain.engine.RecordExport
import com.example.domain.engine.ReportFilter
import com.example.domain.engine.ReportKind
import com.example.domain.engine.ReportPeriod
import com.example.domain.engine.ReportRow
import com.example.domain.engine.Statement
import com.example.domain.engine.StatementReports
import com.example.ui.components.StitchDropdownField
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPickerField
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.shortLabel
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note
import com.example.ui.screens.salary.PageList

/** The chosen period as a short text that survives rotation: "2026-12", "FY2026" or "from..to" in millis. */
internal fun periodOf(key: String): ReportPeriod = when {
    key.startsWith("FY") -> ReportPeriod.year(FinancialYear(key.drop(2).toInt()))
    ".." in key -> ReportPeriod.days(key.substringBefore("..").toLong(), key.substringAfter("..").toLong())
    else -> ReportPeriod.month(key)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeriodField(data: ReportData, key: String?, allTime: Boolean = false, onChange: (String?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val month = DateUtils.currentMonthKey(data.now)
    val months = (0..11).map { DateUtils.shiftMonthKey(month, -it) }
    val options = buildList<Pair<String?, String>> {
        if (allTime) add(null to "All time")
        data.years.forEach { add("FY${it.startYear}" to it.label) }
        months.forEach { add(it to DateUtils.formatMonthLabel(it)) }
        add("pick" to "Choose dates…")
        if (key != null && ".." in key) add(key to periodOf(key).label)
    }
    StitchDropdownField("Period", options, key, { if (it == "pick") picking = true else onChange(it) }, testTag = "report_period")
    if (!picking) return
    val state = rememberDateRangePickerState()
    DatePickerDialog(onDismissRequest = { picking = false }, confirmButton = {
        TextButton(enabled = state.selectedStartDateMillis != null, onClick = {
            val from = state.selectedStartDateMillis!!
            onChange("${DateUtils.utcDayToLocal(from)}..${DateUtils.utcDayToLocal(state.selectedEndDateMillis ?: from)}"); picking = false
        }) { Text("Use these dates") }
    }, dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } }) {
        // The built-in "Start date – End date" line breaks mid-word at large text sizes.
        DateRangePicker(state, title = null, headline = { Text("First and last day", style = StitchTextStyles.titleMd, modifier = Modifier.padding(16.dp)) }, showModeToggle = true, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun ReportsOverviewPage(data: ReportData?, masked: Boolean, go: (String) -> Unit) = PageList("reports_overview") {
    if (data == null) { item { Lead("Reports", "Adding up…") { LinearProgressIndicator(Modifier.fillMaxWidth()) } }; return@PageList }
    val fy = data.years.first()
    val year = data.statement(ReportKind.SUMMARY, ReportPeriod.year(fy))
    val month = data.statement(ReportKind.SUMMARY, data.thisMonth)
    item { Lead("${fy.label}, April to March", MoneyFormatter.formatPaise(year.headlinePaise, masked), "Net savings so far, worked out on this phone. Pick a statement to view or export.") }
    item { StitchSectionHeader("Periodic statements"); StitchHairline() }
    item { LinkRow("Monthly financial report", "${month.period} · ${MoneyFormatter.formatPaise(month.headlinePaise, masked)} net savings", "report_month") { go("report:SUMMARY:${DateUtils.currentMonthKey(data.now)}") } }
    item { LinkRow("Annual summary", "${year.period} · ${MoneyFormatter.formatPaise(year.headlinePaise, masked)} net savings", "report_year") { go("report:SUMMARY:FY${fy.startYear}") } }
    item { StitchSectionHeader("Statements by topic", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
    items(ReportKind.entries.drop(1)) { k ->
        val s = data.statement(k, if (k == ReportKind.BUDGETS) data.thisMonth else ReportPeriod.year(fy))
        StitchListRow(k.title, supporting = k.note, onClick = { go("report:${k.name}:" + if (k == ReportKind.BUDGETS) DateUtils.currentMonthKey(data.now) else "FY${fy.startYear}") }, showBottomDivider = true, modifier = Modifier.testTag("report_${k.name}"),
            trailing = { StitchTag(MoneyFormatter.formatCompactPaise(s.headlinePaise, masked), MaterialTheme.colorScheme.onSurfaceVariant) })
    }
}

@Composable
internal fun ReportPage(kind: ReportKind, firstPeriod: String, data: ReportData?, masked: Boolean, onExport: (Statement, ExportFormat) -> Unit) {
    var key by rememberSaveable { mutableStateOf(firstPeriod) }
    var place by rememberSaveable { mutableStateOf<String?>(null) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    if (data == null) { PageList("report_page") { item { Lead(kind.title, "Adding up…") { LinearProgressIndicator(Modifier.fillMaxWidth()) } } }; return }
    val s = remember(data, kind, key, place, category) { data.statement(kind, periodOf(key), ReportFilter(place, category)) }
    PageList("report_page") {
        if (kind.usesPeriod) item {
            PeriodField(data, key) { key = it!! }
            if (kind.usesFilters) {
                val places = data.records.accounts.filter { !it.isDeleted }.map { it.id to it.shortLabel() } + data.records.creditCards.filter { !it.isDeleted }.map { it.id to "${it.bankName} card ••${it.lastFourDigits}" }
                StitchDropdownField("Account or card", listOf<Pair<String?, String>>(null to "All") + places, place, { place = it }, testTag = "report_place")
                val types = StatementReports.categoryTypes(kind)
                StitchDropdownField("Category", listOf<Pair<String?, String>>(null to "All") + data.records.categories.filter { !it.isDeleted && it.type in types }.sortedBy { it.name }.map { it.id to it.name }, category, { category = it }, testTag = "report_category")
            }
        }
        item {
            Lead("OpenFinance · statement preview", kind.title, "Period: ${s.period} · INR (₹)", modifier = Modifier.padding(top = 16.dp).testTag("report_figure")) {
                StitchHairline()
                Text(s.headline, style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(MoneyFormatter.formatPaise(s.headlinePaise, masked), style = StitchTextStyles.displayMobile)
                Note("Added up on this phone from your records. The lines below are what the export contains.")
            }
        }
        items(s.notes) { Note(it, Modifier.padding(top = 8.dp)) }
        statement(s, masked)
        item {
            MainButton("Export as PDF", "report_pdf") { onExport(s, ExportFormat.PDF) }
            QuietButton("Export as CSV", "report_csv") { onExport(s, ExportFormat.CSV) }
        }
    }
}

private const val SHOWN = 200

private fun LazyListScope.statement(s: Statement, masked: Boolean) = s.sections.forEachIndexed { i, sec ->
    item { StitchSectionHeader(sec.title); StitchHairline() }
    if (sec.rows.isEmpty()) item { Note(sec.empty, Modifier.padding(vertical = 12.dp)) }
    items(sec.rows.take(SHOWN), key = null) { ReportLine(it, masked) }
    if (sec.rows.size > SHOWN) item { Note("${sec.rows.size - SHOWN} more. The export has them all.", Modifier.padding(vertical = 12.dp)) }
}

@Composable
private fun ReportLine(r: ReportRow, masked: Boolean) {
    // Details can name amounts too, so they are hidden with the balances.
    val detail = if (masked && '₹' in r.detail) "" else r.detail
    if (r.strong) StitchKeyValue(r.label + if (detail.isEmpty()) "" else ", $detail", MoneyFormatter.formatPaise(r.paise ?: 0, masked))
    else StitchListRow(r.label, supporting = detail, showBottomDivider = true, titleStyle = StitchTextStyles.bodyLg, trailing = { r.paise?.let { Text(MoneyFormatter.formatPaise(it, masked), style = StitchTextStyles.labelLg) } })
}

@Composable
internal fun ExportOverviewPage(go: (String) -> Unit, actions: DataActions) = PageList("export_overview") {
    item { Lead("An export is not a backup", note = "CSV, JSON and PDF files can be read by anyone who has them. To bring everything back later, with documents, make an encrypted backup.", labelColor = MaterialTheme.colorScheme.error) }
    item { StitchSectionHeader("Export"); StitchHairline() }
    item { LinkRow("Records", "Transactions, accounts, loans and more, as CSV, JSON or PDF", "export_records") { go("exportFormat") } }
    item { LinkRow("Reports", "Monthly, yearly and topic statements as PDF or CSV", "export_reports") { go("reports") } }
    item { LinkRow("Encrypted backup (.ofbak)", "Everything, protected by your passphrase", "export_backup") { go("create") } }
    item { LinkRow("Legacy backup (.pwbackup)", "Password-protected, for older OpenFinance versions", "export_legacy", actions.exportLegacy) }
}

@Composable
internal fun ExportFormatPage(s: ExportState, onChange: (ExportFormat) -> Unit, onNext: () -> Unit) = PageList("export_format_page") {
    item { Lead("Made on this phone", note = "The file is put together here and saved where you choose. Nothing is uploaded.") }
    item { StitchSectionHeader("Choose a format"); StitchHairline() }
    items(ExportFormat.entries) { f -> ChoiceRow(f.title, f.note + " · Not encrypted", s.format == f, "format_${f.name}") { onChange(f) } }
    item { MainButton("Continue", "format_next", onClick = onNext) }
}

@Composable
internal fun ExportScopePage(s: ExportState, data: ReportData?, onChange: ((ExportState) -> ExportState) -> Unit, onNext: () -> Unit) {
    var key by rememberSaveable { mutableStateOf<String?>(null) }
    PageList("export_scope_page") {
        if (data == null) { item { LinearProgressIndicator(Modifier.fillMaxWidth()) }; return@PageList }
        if (s.format != ExportFormat.JSON) item { PeriodField(data, key, allTime = true) { k -> key = k; onChange { it.copy(period = k?.let(::periodOf)) } }; if (s.format == ExportFormat.CSV) Note("Applies to transactions. Other records are exported as they are today.", Modifier.padding(top = 4.dp)) }
        when (s.format) {
            ExportFormat.CSV -> {
                item { StitchSectionHeader("Records"); StitchHairline() }
                items(ExportKind.entries) { k ->
                    val count = remember(data, k, s.period, s.transfers) { RecordExport.rows(k, data.records, s.period, s.transfers).second.size }
                    TickRow(k.title, plural(count, "row"), k in s.kinds, "kind_${k.name}") { on -> onChange { it.copy(kinds = if (on) it.kinds + k else it.kinds - k) } }
                }
                item { TickRow("Leave out transfers", "Moves between your own accounts and card bill payments", !s.transfers, "export_transfers") { on -> onChange { it.copy(transfers = !on) } } }
            }
            ExportFormat.JSON -> item { Lead("Everything", plural(data.records.recordCount, "record"), "JSON always holds all records, without documents, PINs, keys or UAN digits.") }
            ExportFormat.PDF -> item { Note("Income, spending, savings, top categories and payees. For other statements, use Reports.", Modifier.padding(top = 12.dp)) }
        }
        item { MainButton("Preview", "scope_next", enabled = s.format != ExportFormat.CSV || s.kinds.isNotEmpty(), onClick = onNext) }
    }
}

@Composable
internal fun ExportFilePage(s: ExportState, onSave: () -> Unit, onDone: () -> Unit) = PageList("export_file_page") {
    val file = s.ready
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when {
        s.savedAs != null && file != null -> {
            item { Lead("Saved and read back", file.summary, "${file.name} · ${size(file.bytes.size.toLong())}", good(), live.testTag("export_saved")) }
            item { Note("Not encrypted. Delete it when you no longer need it.", Modifier.padding(top = 12.dp)); MainButton("Done", "export_done", onClick = onDone) }
        }
        s.busy -> item { Lead(if (file == null) "Preparing" else "Saving", file?.name ?: "Your file", modifier = live) { LinearProgressIndicator(Modifier.fillMaxWidth()) } }
        s.error != null -> item { Lead("Not saved", "The export stopped", s.error, MaterialTheme.colorScheme.error, live); if (file != null) MainButton("Try again", "export_save", onClick = onSave); QuietButton("Close", "export_done", onDone) }
        file != null -> {
            item { Lead("Not encrypted", file.summary, "${file.name} · ${size(file.bytes.size.toLong())}. Anyone who has this file can read it.", MaterialTheme.colorScheme.error) }
            if (file.sample.isNotEmpty()) item {
                StitchSectionHeader("First lines")
                StitchTonalBand { Column(Modifier.horizontalScroll(rememberScrollState()).padding(16.dp)) { Text(file.sample, style = StitchTextStyles.monoSm, softWrap = false) } }
            }
            item { MainButton("Save to this phone", "export_save", onClick = onSave) }
        }
        else -> item { Note("Nothing to export.") }
    }
}
