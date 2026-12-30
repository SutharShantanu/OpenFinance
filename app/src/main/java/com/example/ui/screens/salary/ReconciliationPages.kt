package com.example.ui.screens.salary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.TransactionEntity
import com.example.domain.engine.SalaryReconciliationEngine
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchFigure
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand

@Composable
private fun MatchRow(month: SalaryMonth, d: SalaryData, go: (String) -> Unit) = StitchListRow(
    title = monthName(month.key),
    supporting = "${month.rec.payslipNetPaise?.let { "Payslip" } ?: "Expected"} ${(month.rec.payslipNetPaise ?: month.rec.expectedNetPaise)?.let { MoneyFormatter.formatPaise(it, d.masked) } ?: "not recorded"}" +
        " · Credited ${MoneyFormatter.formatPaise(month.rec.actualBankTotalPaise, d.masked)}",
    onClick = { go("match:${month.key}") }, showBottomDivider = true,
    trailing = {
        Column(horizontalAlignment = Alignment.End) {
            if (month.rec.discrepancyPaise != 0L && month.credits.isNotEmpty()) StitchAmount(month.rec.discrepancyPaise, d.masked, showPlusForPositive = true)
            StitchTag(statusText(month), statusColor(month))
        }
    }
)

@Composable
internal fun ReconciliationPage(d: SalaryData, go: (String) -> Unit) {
    val year = d.months.filter { it.key in d.currentYear }
    val review = year.filter { it.needsReview }
    PageList("reconciliation_page") {
        item {
            StitchTonalBand {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${d.currentYear.label} matched", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${year.size - review.size} of ${year.size}", style = StitchTextStyles.displayMobile, modifier = Modifier.weight(1f))
                        if (review.isNotEmpty()) StitchTag("${review.size} to review", MaterialTheme.colorScheme.error)
                    }
                    StitchHairline()
                    Row {
                        StitchFigure("Payslips", "${year.count { it.hasSlip }}", Modifier.weight(1f))
                        StitchFigure("Bank credits", "${year.sumOf { it.credits.size }}", Modifier.weight(1f))
                    }
                    StitchHairline()
                    StitchFigure("Difference in months to review", MoneyFormatter.formatPaise(review.filter { it.credits.isNotEmpty() }.sumOf { it.rec.discrepancyPaise }, d.masked, showPlusSign = true))
                }
            }
            Note("This page only compares. It never adds or changes entries on its own.", Modifier.padding(top = 12.dp))
        }
        item {
            StitchSectionHeader("Needs review", Modifier.padding(top = 20.dp), actionLabel = "All months", onActionClick = { go("reconcileLog") })
            StitchHairline()
            if (review.isEmpty()) Note(if (year.isEmpty()) "Import a payslip or file a salary credit to start comparing." else "Every month matches or was checked by you.", Modifier.padding(vertical = 16.dp))
            review.forEach { MatchRow(it, d, go) }
        }
        val matched = year - review.toSet()
        if (matched.isNotEmpty()) item {
            StitchSectionHeader("Matched", Modifier.padding(top = 20.dp))
            StitchHairline()
            matched.forEach { MatchRow(it, d, go) }
        }
    }
}

@Composable
internal fun ReconciliationLogPage(d: SalaryData, go: (String) -> Unit) = PageList("reconciliation_log_page") {
    if (d.months.isEmpty()) item { Note("Nothing to compare yet.", Modifier.padding(vertical = 24.dp)) }
    d.months.groupBy { com.example.domain.engine.FinancialYear.ofMonth(it.key) }.forEach { (year, months) ->
        item(key = year?.startYear ?: 0) {
            StitchSectionHeader(year?.label ?: "Other", Modifier.padding(top = 12.dp))
            StitchHairline()
            months.forEach { MatchRow(it, d, go) }
        }
    }
}

@Composable
internal fun MatchPage(key: String, d: SalaryData, onConfirm: (SalaryMonth) -> Unit, onUse: (TransactionEntity) -> Unit, onImport: () -> Unit) {
    val month = d.months.firstOrNull { it.key == key } ?: return MissingPage()
    val rec = month.rec
    val m = d.masked
    val due = SalaryReconciliationEngine.expectedPayDateMillis(key, month.record?.payDayOfMonth ?: 3)
    PageList("match_page") {
        item {
            StitchTonalBand {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row {
                        StitchTag(statusText(month), statusColor(month), Modifier.weight(1f))
                        if (month.credits.isNotEmpty() && rec.discrepancyPaise != 0L) StitchAmount(rec.discrepancyPaise, m, showPlusForPositive = true)
                    }
                    StitchHairline()
                    Row {
                        StitchFigure(if (rec.payslipNetPaise != null) "Payslip net" else "Expected net", (rec.payslipNetPaise ?: rec.expectedNetPaise)?.let { MoneyFormatter.formatPaise(it, m) } ?: "Not recorded", Modifier.weight(1f))
                        StitchFigure("Bank credit", MoneyFormatter.formatPaise(rec.actualBankTotalPaise, m), Modifier.weight(1f))
                    }
                }
            }
            StitchSectionHeader("Why this status", Modifier.padding(top = 20.dp))
            Text(explain(month, m), style = StitchTextStyles.bodyMd, modifier = Modifier.testTag("match_reason"))
        }
        item {
            StitchSectionHeader("Comparison", Modifier.padding(top = 20.dp))
            StitchHairline()
            StitchKeyValue("Expected net from setup", rec.expectedNetPaise?.let { MoneyFormatter.formatPaise(it, m) } ?: "Not set up")
            StitchKeyValue("Payslip gross", rec.payslipGrossPaise?.let { MoneyFormatter.formatPaise(it, m) } ?: "No payslip")
            StitchKeyValue("Payslip deductions", month.takeIf { it.hasSlip }?.deductionsPaise?.let { MoneyFormatter.formatPaise(it, m) } ?: "No payslip")
            StitchKeyValue("Payslip net", rec.payslipNetPaise?.let { MoneyFormatter.formatPaise(it, m) } ?: "No payslip")
            due?.let { StitchKeyValue("Expected pay date", com.example.core.util.DateUtils.formatShortDate(it)) }
            if (rec.bonusAndReimbursementPaise > 0L) StitchKeyValue("Bonus or reimbursement that month", rec.bonusAndReimbursementPaise, m)
        }
        item {
            StitchSectionHeader("Bank credits counted", Modifier.padding(top = 20.dp))
            StitchHairline()
            if (month.credits.isEmpty()) Note("None yet.", Modifier.padding(vertical = 16.dp))
            month.credits.forEach { tx ->
                StitchListRow(
                    tx.merchant.ifBlank { "Salary" }, supporting = listOfNotNull(creditDate(tx), d.accountName(tx.accountId)).joinToString(" · "),
                    showBottomDivider = true, trailing = { StitchAmount(tx.amountPaise, m, showPlusForPositive = true) }
                )
            }
        }
        val candidates = if (rec.isReconciled) emptyList() else salaryCreditCandidates(month, d.transactions, d.months.flatMap { it.rec.matchedTransactionIds }.toSet())
        if (candidates.isNotEmpty()) item {
            StitchSectionHeader("Could one of these be it?", Modifier.padding(top = 20.dp))
            Note("Income near the pay date with a similar amount. Choosing one files it under Salary; its amount and account stay the same.", Modifier.padding(bottom = 8.dp))
            StitchHairline()
            candidates.forEach { tx ->
                StitchListRow(
                    tx.merchant.ifBlank { "Income" }, supporting = listOfNotNull(creditDate(tx), d.accountName(tx.accountId), MoneyFormatter.formatPaise(tx.amountPaise, m)).joinToString(" · "),
                    showBottomDivider = true, trailing = { StitchTextAction("Use this", { onUse(tx) }) }
                )
            }
        }
        item {
            Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (month.needsReview && month.slip != null && month.credits.isNotEmpty())
                    StitchPillButton("Mark difference as checked", { onConfirm(month) }, Modifier.fillMaxWidth().testTag("match_confirm"))
                if (!month.hasSlip) StitchPillButton("Import payslip", onImport, Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
