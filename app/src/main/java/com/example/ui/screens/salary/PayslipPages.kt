package com.example.ui.screens.salary

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.PayslipRecordEntity
import com.example.domain.engine.FinancialYear
import com.example.platform.drive.SalarySlips
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchFormSheet
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSearchField
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchUnderlineTabs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun slipNote(month: SalaryMonth) = listOfNotNull(
    month.slip?.employerName?.ifBlank { null } ?: month.record?.employerName,
    when {
        month.slip == null && month.driveSlip == null -> null
        month.slip?.isLocked == true || (month.slip == null && month.driveSlip?.locked == true) -> "Password-protected"
        month.slip?.reviewedByUser == true -> "Reviewed by you"
        else -> "From Google Drive"
    }
).joinToString(" · ")

@Composable
private fun SlipRow(month: SalaryMonth, d: SalaryData, go: (String) -> Unit) = StitchListRow(
    title = monthName(month.key), supporting = slipNote(month), onClick = { go("payslip:${month.key}") }, showBottomDivider = true,
    trailing = { month.rec.payslipNetPaise?.let { StitchAmount(it, d.masked) } }
)

@Composable
private fun MissingRow(month: SalaryMonth, d: SalaryData, onImport: () -> Unit) = StitchListRow(
    title = "${monthName(month.key)} payslip missing",
    supporting = "Bank credit ${MoneyFormatter.formatPaise(month.rec.actualBankTotalPaise, d.masked)} is recorded",
    onClick = onImport, showBottomDivider = true, trailing = { StitchTag("Import", MaterialTheme.colorScheme.primary) }
)

@Composable
internal fun PayslipsPage(d: SalaryData, go: (String) -> Unit, onImport: () -> Unit, onManual: () -> Unit) {
    val t = yearTotals(d.currentYear, d.months)
    val slips = d.months.filter { it.hasSlip }
    PageList("payslips_page") {
        item {
            Band(
                "${d.currentYear.label} gross on payslips", t.gross.takeIf { t.slips > 0 }, d.masked, tag = "${t.slips} of ${t.months}", tagColor = MaterialTheme.colorScheme.onSurfaceVariant,
                figures = listOf("Deductions" to (if (t.slips > 0) MoneyFormatter.formatPaise(t.deductions, d.masked) else "Not recorded"), "Latest payslip" to (slips.firstOrNull()?.let { monthName(it.key) } ?: "None yet"))
            )
        }
        if (d.missingSlips.isNotEmpty()) item {
            StitchSectionHeader("Missing", Modifier.padding(top = 20.dp))
            StitchHairline()
            d.missingSlips.take(3).forEach { MissingRow(it, d, onImport) }
        }
        item {
            StitchSectionHeader("Add payslips", Modifier.padding(top = 20.dp))
            StitchHairline()
            LinkRow("Import a PDF", "Read on this phone; you check the figures before saving", "payslip_import", onImport)
            LinkRow("Enter one by hand", null, "payslip_manual", onManual)
            LinkRow("Find in Google Drive", if (d.driveNeedsConsent) "Not connected" else "Connected, read-only") { go("discover") }
            LinkRow("Compare payslips") { go("payslipCompare") }
        }
        item {
            StitchSectionHeader("Recent payslips", Modifier.padding(top = 20.dp), actionLabel = "Full library", onActionClick = { go("library") })
            StitchHairline()
            if (slips.isEmpty()) Note("No payslips saved yet.", Modifier.padding(vertical = 16.dp))
            slips.take(3).forEach { SlipRow(it, d, go) }
        }
    }
}

@Composable
internal fun PayslipLibraryPage(d: SalaryData, go: (String) -> Unit, onImport: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val years = FinancialYear.available(d.months.filter { it.hasSlip }.map { it.key }, d.now)
    val q = query.trim()
    fun matches(month: SalaryMonth) = q.isEmpty() || listOf(monthName(month.key), month.key, slipNote(month), month.slip?.localFileName.orEmpty(), month.driveSlip?.fileName.orEmpty())
        .any { it.contains(q, ignoreCase = true) }
    PageList("payslip_library_page") {
        item {
            StitchSearchField(query, { query = it }, "Search month, employer or file")
            StitchUnderlineTabs(
                listOf(StitchTab("All"), StitchTab("Missing (${d.missingSlips.size})")) + years.map { StitchTab(it.label) }, tab.coerceAtMost(years.size + 1), { tab = it }
            )
        }
        if (tab == 1) {
            val shown = d.missingSlips.filter(::matches)
            if (shown.isEmpty()) item { Note("Every month with a salary credit has a payslip.", Modifier.padding(vertical = 24.dp)) }
            items(shown, key = { it.key }) { MissingRow(it, d, onImport) }
        } else {
            val year = years.getOrNull(tab - 2)
            val shown = d.months.filter { it.hasSlip && matches(it) && (year == null || it.key in year) }
            if (shown.isEmpty()) item { Note(if (q.isEmpty()) "No payslips here yet." else "No payslip matches “$q”.", Modifier.padding(vertical = 24.dp)) }
            items(shown, key = { it.key }) { SlipRow(it, d, go) }
        }
    }
}

@Composable
internal fun PayslipPage(key: String, d: SalaryData, go: (String) -> Unit, onEdit: (PayslipRecordEntity) -> Unit, onDelete: (PayslipRecordEntity) -> Unit) {
    val month = d.months.firstOrNull { it.key == key && it.hasSlip } ?: return MissingPage()
    val slip = month.slip
    val context = LocalContext.current
    val file = slip?.localFilePath?.let(::File) ?: month.driveSlip?.let { SalarySlips.pdfFile(context, it.fileId) }
    val hasDocument = slip?.localFilePath != null || month.driveSlip != null
    var previewing by rememberSaveable { mutableStateOf(false) }
    PageList("payslip_page") {
        item {
            Band(
                "Net salary on payslip", month.rec.payslipNetPaise, d.masked, tag = statusText(month), tagColor = statusColor(month),
                figures = listOf(
                    "Bank credit" to if (month.credits.isEmpty()) "None yet" else MoneyFormatter.formatPaise(month.rec.actualBankTotalPaise, d.masked),
                    "Credited on" to (month.credits.firstOrNull()?.let(::creditDate) ?: "—")
                )
            )
        }
        item {
            StitchSectionHeader("Document", Modifier.padding(top = 20.dp))
            StitchHairline()
            StitchKeyValue("Employer", slip?.employerName?.ifBlank { null } ?: month.record?.employerName ?: "Not recorded")
            StitchKeyValue("Pay period", monthName(key))
            StitchKeyValue("Salary setup", month.record?.let { "${it.designation}, from ${com.example.core.util.DateUtils.formatShortDate(it.effectiveDateMillis)}" } ?: "None")
            StitchKeyValue("Source", when (slip?.source) { "SAF_PDF" -> "PDF from this phone"; "MANUAL" -> "Entered by you"; null -> "Google Drive"; else -> slip.source })
            (slip?.localFileName?.ifBlank { null } ?: month.driveSlip?.fileName)?.let { StitchKeyValue("File", it) }
            if (slip?.notes?.isNotBlank() == true) StitchKeyValue("Notes", slip.notes)
        }
        item { MonthFigures(month, d) }
        if (month.otherSlips.isNotEmpty()) item {
            StitchSectionHeader("More payslips for this month", Modifier.padding(top = 20.dp))
            StitchHairline()
            month.otherSlips.forEach { other ->
                StitchListRow(
                    other.employerName.ifBlank { other.localFileName.ifBlank { "Payslip" } }, supporting = "Tap to view or edit the figures", onClick = { onEdit(other) }, showBottomDivider = true,
                    trailing = { StitchTextAction("Delete", { onDelete(other) }, color = MaterialTheme.colorScheme.error) }
                )
            }
        }
        item {
            val soft = MaterialTheme.colorScheme.surfaceContainerHigh
            val onSoft = MaterialTheme.colorScheme.onSurface
            Column(Modifier.padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasDocument) StitchPillButton("Open document", { previewing = true }, Modifier.fillMaxWidth())
                if (slip != null) StitchPillButton("Edit figures", { onEdit(slip) }, Modifier.fillMaxWidth().testTag("payslip_edit"), containerColor = soft, contentColor = onSoft)
                StitchPillButton("Compare with another month", { go("payslipCompare") }, Modifier.fillMaxWidth(), containerColor = soft, contentColor = onSoft)
                if (slip != null) StitchTextAction("Delete payslip", { onDelete(slip) }, color = MaterialTheme.colorScheme.error)
                else Note("This payslip is read from Google Drive. Its figures can't be edited here.")
            }
        }
    }
    if (previewing) PayslipPreview("${monthName(key)} payslip", file, d.onMessage) { previewing = false }
}

/** The stored PDF, page by page, with a copy-out through the system file picker. */
@Composable
private fun PayslipPreview(title: String, file: File?, onMessage: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val width = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val pages by produceState<Result<List<android.graphics.Bitmap>>?>(null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                check(file != null && file.exists()) { "The PDF isn't on this phone. Import it or sync Google Drive again. Your saved figures are not affected." }
                android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    android.graphics.pdf.PdfRenderer(fd).use { r ->
                        (0 until r.pageCount).map { i ->
                            r.openPage(i).use { page ->
                                android.graphics.Bitmap.createBitmap(width, width * page.height / page.width, android.graphics.Bitmap.Config.ARGB_8888).also {
                                    it.eraseColor(android.graphics.Color.WHITE)
                                    page.render(it, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                }
                            }
                        }
                    }
                }
            }.recoverCatching { throw if (it is SecurityException) IllegalStateException("This PDF has a password, so it can't be shown here. Save a copy and open it in a PDF app.") else it }
        }
    }
    val saveCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        if (uri != null && file != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } } }.isSuccess }
            onMessage(if (ok) "Copy saved." else "Could not save the copy.")
        }
    }
    StitchFormSheet(title = title, onDismiss = onDismiss, scrollableContent = false) {
        if (file?.exists() == true) StitchTextAction("Save a copy", { saveCopy.launch("payslip.pdf") }, Modifier.align(Alignment.End))
        val loaded = pages
        when {
            loaded == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(32.dp))
            loaded.isFailure -> Note(loaded.exceptionOrNull()?.message ?: "This PDF can't be shown.", Modifier.padding(vertical = 24.dp).testTag("payslip_preview_error"))
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(loaded.getOrThrow().size) { i ->
                    Image(loaded.getOrThrow()[i].asImageBitmap(), "Page ${i + 1} of $title", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                }
            }
        }
    }
}

@Composable
internal fun PayslipDiscoveryPage(d: SalaryData, onImport: () -> Unit, onSyncDrive: () -> Unit) = PageList("payslip_discovery_page") {
    item {
        com.example.ui.components.StitchTonalBand {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.material3.Text("You choose what is read", style = com.example.ui.components.StitchTextStyles.titleMd)
                Note("Google's permission lets OpenFinance see every file in your Drive, but not change any. It only looks for PDFs in folders named like “salary” or “payslip”, and reads them on this phone.")
            }
        }
        StitchSectionHeader("Sources", Modifier.padding(top = 20.dp))
        StitchHairline()
        StitchListRow("This phone", supporting = "Pick a PDF with the system file picker", onClick = onImport, showBottomDivider = true, trailing = { StitchTag("Choose", MaterialTheme.colorScheme.primary) })
        StitchListRow(
            "Google Drive",
            supporting = when {
                d.driveLoading -> "Reading payslips…"
                d.driveNeedsConsent -> "Not connected"
                else -> "Connected · ${d.months.count { it.driveSlip != null }} payslips found"
            },
            onClick = onSyncDrive, showBottomDivider = true, modifier = Modifier.testTag("payslip_drive"),
            trailing = { if (d.driveLoading) CircularProgressIndicator(Modifier.padding(4.dp)) else StitchTag(if (d.driveNeedsConsent) "Connect" else "Sync now", MaterialTheme.colorScheme.primary) }
        )
    }
}
