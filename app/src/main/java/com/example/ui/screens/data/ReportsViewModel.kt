package com.example.ui.screens.data

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.DateUtils
import com.example.data.local.entity.BackupGroup
import com.example.data.local.entity.OpenFinanceBackupPayload
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.Csv
import com.example.domain.engine.ExportKind
import com.example.domain.engine.FinancialYear
import com.example.domain.engine.InvestmentEngine
import com.example.domain.engine.NetWorthBreakdown
import com.example.domain.engine.RecordExport
import com.example.domain.engine.ReportFilter
import com.example.domain.engine.ReportKind
import com.example.domain.engine.ReportPeriod
import com.example.domain.engine.Statement
import com.example.domain.engine.StatementReports
import com.example.platform.backup.BackupProblem
import com.example.platform.backup.LocalBackups
import com.example.platform.files.StatementPdf
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** All records, read once, with the net worth the rest of the app shows. */
class ReportData(val records: OpenFinanceBackupPayload, val netWorth: NetWorthBreakdown, val now: Long) {
    val thisMonth: ReportPeriod get() = ReportPeriod.month(DateUtils.currentMonthKey(now))
    val years: List<FinancialYear> = FinancialYear.available(records.transactions.filter { !it.isDeleted }.map { DateUtils.monthKeyFromMillis(it.timestampMillis) }, now)
    fun statement(kind: ReportKind, period: ReportPeriod, filter: ReportFilter = ReportFilter()): Statement = StatementReports.build(kind, period, records, netWorth, filter, now)
}

enum class ExportFormat(val title: String, val note: String, val extension: String, val mime: String) {
    CSV("CSV (spreadsheet)", "Opens in Excel or Google Sheets", "csv", "text/csv"),
    JSON("JSON (structured data)", "Every field, for other tools. Can be opened again under Restore", "json", "application/json"),
    PDF("PDF (readable statement)", "A report for your records or accountant", "pdf", "application/pdf")
}

/** A file made in memory, shown to the user before it is saved. */
class ReadyFile(val name: String, val mime: String, val bytes: ByteArray, val summary: String, val sample: String)

data class ExportState(
    val format: ExportFormat = ExportFormat.CSV,
    val kinds: Set<ExportKind> = setOf(ExportKind.TRANSACTIONS),
    /** Null for all time. Applies to transactions. */
    val period: ReportPeriod? = null,
    val transfers: Boolean = true,
    val busy: Boolean = false,
    val ready: ReadyFile? = null,
    val savedAs: String? = null,
    val error: String? = null
)

class ReportsViewModel(private val repo: FinanceRepository, private val prefs: UserPreferencesRepository) : ViewModel() {
    val data = MutableStateFlow<ReportData?>(null)
    val export = MutableStateFlow(ExportState())
    private var job: Job? = null

    fun refresh() {
        viewModelScope.launch(Dispatchers.Default) {
            val records = repo.backupPayload()
            data.value = ReportData(
                records,
                InvestmentEngine.computeNetWorthBreakdown(
                    repo.accounts.first(), repo.creditCards.first(), repo.loans.first(), repo.transactions.first(), repo.netWorthInvestments.first(), repo.personDebts.first(),
                    splitup = prefs.preferences.first().splitup
                ),
                System.currentTimeMillis()
            )
        }
    }

    fun change(edit: (ExportState) -> ExportState) = export.update { edit(it).copy(ready = null, savedAs = null, error = null) }

    /** Makes the file for a report. */
    fun prepare(statement: Statement, format: ExportFormat) = make {
        val name = "OpenFinance ${statement.title} ${statement.period}".replace(Regex("[^A-Za-z0-9]+"), "_").trim('_')
        val rows = statement.sections.sumOf { it.rows.size }
        val text = StatementReports.csv(statement)
        if (format == ExportFormat.PDF) ReadyFile("$name.pdf", format.mime, StatementPdf.render(statement, DateUtils.formatShortDate(System.currentTimeMillis())), "${statement.title}, ${plural(rows, "line")}", "")
        else ReadyFile("$name.csv", format.mime, bom(text), plural(rows, "line"), text.lineSequence().take(6).joinToString("\n"))
    }

    /** Makes the file for the chosen records. */
    fun prepareRecords() = make {
        val s = export.value
        val d = repo.backupPayload()
        val stamp = DateUtils.isoDay(System.currentTimeMillis())
        when (s.format) {
            ExportFormat.CSV -> {
                val tables = ExportKind.entries.filter { it in s.kinds }.map { it to RecordExport.rows(it, d, s.period, s.transfers) }
                val count = tables.sumOf { it.second.second.size }
                val (header, rows) = tables.first().second
                val sample = Csv.table(header, rows.take(4)).trimEnd()
                if (tables.size == 1) ReadyFile("OpenFinance_${tables.first().first.file}_$stamp.csv", s.format.mime, bom(Csv.table(header, rows)), plural(count, "row"), sample)
                else ReadyFile("OpenFinance_$stamp.zip", "application/zip", ByteArrayOutputStream().also { out ->
                    ZipOutputStream(out).use { zip -> tables.forEach { (kind, t) -> zip.putNextEntry(ZipEntry("${kind.file}.csv")); zip.write(bom(Csv.table(t.first, t.second))); zip.closeEntry() } }
                }.toByteArray(), "${plural(count, "row")} in ${tables.size} CSV files", sample)
            }
            ExportFormat.JSON -> {
                val text = repo.exportJsonBackupString(plainText = true)
                ReadyFile("OpenFinance_$stamp.json", s.format.mime, text.toByteArray(), plural(d.recordCount, "record"), text.lineSequence().take(8).joinToString("\n"))
            }
            ExportFormat.PDF -> {
                val period = s.period ?: d.transactions.filter { !it.isDeleted }.map { it.timestampMillis }.let { if (it.isEmpty()) ReportPeriod.month(DateUtils.currentMonthKey()) else ReportPeriod.days(it.min(), it.max()) }
                val report = ReportData(d, InvestmentEngine.computeNetWorthBreakdown(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()), System.currentTimeMillis()).statement(ReportKind.SUMMARY, period)
                ReadyFile("OpenFinance_$stamp.pdf", s.format.mime, StatementPdf.render(report, DateUtils.formatShortDate(System.currentTimeMillis())), "${report.title}, ${report.period}", "")
            }
        }
    }

    // Excel reads a CSV as UTF-8 only when it starts with this mark; without it, names in Hindi break.
    private fun bom(text: String) = ("\uFEFF" + text).toByteArray()

    private fun make(build: suspend () -> ReadyFile) {
        job?.cancel()
        export.update { it.copy(busy = true, ready = null, savedAs = null, error = null) }
        job = viewModelScope.launch(Dispatchers.Default) {
            try {
                val file = build()
                export.update { it.copy(busy = false, ready = file) }
            } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                export.update { it.copy(busy = false, error = LocalBackups.explain(e).message) }
            }
        }
    }

    /** Writes the prepared file and reads it back. A file that didn't arrive complete is removed. */
    fun save(context: Context, uri: Uri) {
        val file = export.value.ready ?: return
        export.update { it.copy(busy = true, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                (context.contentResolver.openOutputStream(uri, "wt") ?: throw BackupProblem("The file could not be opened for writing.")).use { it.write(file.bytes) }
                val back = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (back != null && !back.contentEquals(file.bytes)) throw BackupProblem("The saved file is not complete.")
                export.update { it.copy(busy = false, savedAs = file.name) }
            } catch (e: Throwable) {
                runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri) }
                if (e is CancellationException) throw e
                export.update { it.copy(busy = false, error = LocalBackups.explain(e).message) }
            }
        }
    }

    fun close() {
        job?.cancel()
        export.update { it.copy(busy = false, ready = null, savedAs = null, error = null) }
    }
}
