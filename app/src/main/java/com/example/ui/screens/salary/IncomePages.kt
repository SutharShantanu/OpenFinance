package com.example.ui.screens.salary

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.IncomeSourceEntity
import com.example.data.local.entity.RecurrenceFrequency
import com.example.domain.engine.FinancialYear
import com.example.domain.engine.IncomeEngine
import com.example.domain.engine.IncomeEntryEvaluation
import com.example.domain.engine.IncomeEntryStatus
import com.example.domain.engine.IncomeSourceKind
import com.example.domain.engine.SalaryEngine
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.components.StitchTextAction
import com.example.ui.theme.LocalFinancialColors

internal fun kindLabel(source: IncomeSourceEntity) = IncomeSourceKind.entries.firstOrNull { it.name == source.kind }?.label ?: source.kind

internal fun evaluate(e: IncomeEntryEntity, now: Long): IncomeEntryEvaluation = IncomeEngine.evaluateEntry(
    e.id, e.sourceId, e.periodKey, e.status, e.expectedAmountPaise, e.receivedAmountPaise, e.expectedDateMillis, now
)

@Composable
private fun entryColor(status: IncomeEntryStatus) = when (status) {
    IncomeEntryStatus.RECEIVED -> LocalFinancialColors.current.income
    IncomeEntryStatus.OVERDUE -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
internal fun IncomePage(d: SalaryData, go: (String) -> Unit, onAdd: () -> Unit, onReceive: (IncomeEntryEntity) -> Unit) {
    val m = d.masked
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val statuses = listOf(null, IncomeEntryStatus.EXPECTED, IncomeEntryStatus.PARTIAL, IncomeEntryStatus.OVERDUE, IncomeEntryStatus.RECEIVED)
    val evaluated = d.entries.map { it to evaluate(it, d.now) }
    val summary = IncomeEngine.summarize(evaluated.map { it.second })
    val thisMonth = d.year(d.currentYear).monthlyBreakdown.first { it.monthKey == d.currentMonth }
    PageList("income_page") {
        item {
            Band(
                "${monthName(d.currentMonth).substringBefore(' ')} income received", thisMonth.totalCashReceivedPaise, m,
                note = "Money that reached your accounts. Expected income is never included.",
                figures = listOf(
                    "Salary" to MoneyFormatter.formatPaise(thisMonth.actualNetSalaryPaise, m),
                    "Everything else" to MoneyFormatter.formatPaise(thisMonth.totalCashReceivedPaise - thisMonth.actualNetSalaryPaise, m),
                    "Still expected" to MoneyFormatter.formatPaise(summary.totalPendingPaise, m),
                    "Overdue" to "${summary.overdueCount}"
                )
            )
        }
        item {
            StitchSectionHeader("Sources", Modifier.padding(top = 20.dp), actionLabel = "Income analytics", onActionClick = { go("analytics") })
            StitchHairline()
            val (archived, active) = d.sources.partition { it.isArchived }
            if (active.isEmpty()) Note("No sources yet. Add freelance clients, rent, interest or dividends to track what is due and what arrived.", Modifier.padding(vertical = 16.dp))
            active.forEach { SourceRow(it, d, go) }
            StitchPillButton("Add income source", onAdd, Modifier.fillMaxWidth().padding(top = 16.dp).testTag("income_add"))
            if (archived.isNotEmpty()) {
                StitchSectionHeader("Archived", Modifier.padding(top = 20.dp))
                StitchHairline()
                archived.forEach { SourceRow(it, d, go) }
            }
        }
        if (d.entries.isNotEmpty()) item {
            StitchSectionHeader("Expected and received", Modifier.padding(top = 20.dp))
            StitchUnderlineTabs(statuses.map { StitchTab(it?.label ?: "All") }, filter, { filter = it })
            val shown = evaluated.filter { statuses[filter] == null || it.second.effectiveStatus == statuses[filter] }
            if (shown.isEmpty()) Note("Nothing with this status.", Modifier.padding(vertical = 16.dp))
            shown.forEach { (entry, ev) -> EntryRow(entry, ev, d.sources.firstOrNull { it.id == entry.sourceId }?.name ?: "Income", m) { onReceive(entry) } }
        }
    }
}

@Composable
private fun SourceRow(source: IncomeSourceEntity, d: SalaryData, go: (String) -> Unit) = StitchListRow(
    title = source.name,
    supporting = listOfNotNull(
        kindLabel(source),
        RecurrenceFrequency.entries.firstOrNull { it.name == source.frequency }?.label,
        "around day ${source.expectedDayOfMonth}", d.accountName(source.accountId)
    ).joinToString(" · "),
    onClick = { go("source:${source.id}") }, showBottomDivider = true,
    trailing = { if (source.expectedAmountPaise > 0L) StitchAmount(source.expectedAmountPaise, d.masked) else StitchChevron() }
)

@Composable
private fun EntryRow(entry: IncomeEntryEntity, ev: IncomeEntryEvaluation, title: String, masked: Boolean, onReceive: () -> Unit) = StitchListRow(
    title = "$title · ${monthName(entry.periodKey)}",
    supporting = when (ev.effectiveStatus) {
        IncomeEntryStatus.RECEIVED -> "Received ${entry.receivedDateMillis?.let(DateUtils::formatShortDate).orEmpty()}"
        IncomeEntryStatus.PARTIAL -> "Received ${MoneyFormatter.formatPaise(ev.receivedAmountPaise, masked)}, ${MoneyFormatter.formatPaise(ev.remainingPaise, masked)} still due"
        IncomeEntryStatus.OVERDUE -> "Was due ${DateUtils.formatShortDate(entry.expectedDateMillis)}"
        else -> "Due ${DateUtils.formatShortDate(entry.expectedDateMillis)}"
    },
    onClick = if (ev.effectiveStatus == IncomeEntryStatus.RECEIVED || ev.effectiveStatus == IncomeEntryStatus.CANCELLED) null else onReceive,
    showBottomDivider = true,
    trailing = {
        Column(horizontalAlignment = Alignment.End) {
            StitchAmount(ev.expectedAmountPaise, masked)
            StitchTag(ev.effectiveStatus.label, entryColor(ev.effectiveStatus))
        }
    }
)

@Composable
internal fun IncomeSourcePage(source: IncomeSourceEntity?, d: SalaryData, onSchedule: () -> Unit, onReceive: (IncomeEntryEntity) -> Unit, onArchive: () -> Unit) {
    source ?: return MissingPage()
    val m = d.masked
    val entries = d.entries.filter { it.sourceId == source.id }.sortedByDescending { it.expectedDateMillis }
    val received = entries.filter { e -> e.receivedDateMillis?.let { FinancialYear.ofMillis(it) == d.currentYear } == true }.sumOf { it.receivedAmountPaise }
    PageList("income_source_page") {
        item {
            Band(
                "${d.currentYear.label} received", received, m, tag = if (source.isArchived) "Archived" else null, tagColor = MaterialTheme.colorScheme.onSurfaceVariant,
                figures = listOf("Type" to kindLabel(source), "Paid into" to (d.accountName(source.accountId) ?: "Not chosen"))
            )
        }
        item {
            StitchSectionHeader("Details", Modifier.padding(top = 20.dp))
            StitchHairline()
            StitchKeyValue("Usual amount", if (source.expectedAmountPaise > 0L) MoneyFormatter.formatPaise(source.expectedAmountPaise, m) else "Varies")
            StitchKeyValue("How often", RecurrenceFrequency.entries.firstOrNull { it.name == source.frequency }?.label ?: source.frequency)
            StitchKeyValue("Usual day", "Day ${source.expectedDayOfMonth}")
            StitchKeyValue("Filed under", d.categoryName(source.categoryId) ?: "Uncategorized")
            if (source.notes.isNotBlank()) StitchKeyValue("Notes", source.notes)
        }
        item {
            StitchSectionHeader("Payments", Modifier.padding(top = 20.dp))
            StitchHairline()
            if (entries.isEmpty()) Note("Nothing expected or received yet.", Modifier.padding(vertical = 16.dp))
            entries.forEach { e -> EntryRow(e, evaluate(e, d.now), source.name, m) { onReceive(e) } }
        }
        item {
            Column(Modifier.padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!source.isArchived) StitchPillButton("Add an expected payment", onSchedule, Modifier.fillMaxWidth().testTag("income_schedule"))
                Note("An expected payment doesn't change any balance until you record that it arrived.", Modifier.padding(top = 8.dp))
                StitchTextAction(if (source.isArchived) "Reactivate source" else "Archive source", onArchive)
            }
        }
    }
}

@Composable
internal fun AnnualPage(d: SalaryData, go: (String) -> Unit) {
    val m = d.masked
    val years = d.years
    val (fy, select) = rememberYear(years)
    val s = d.year(fy)
    PageList("annual_page") {
        item { YearTabs(years, fy, select) }
        item {
            Column(Modifier.padding(top = 16.dp)) {
                Band(
                    "Income received · ${fy.label}", s.totalCashReceivedPaise, m,
                    tag = s.yoyChangeBps?.let { "${SalaryEngine.formatBpsPercent(it)} vs ${fy.previous.label}" },
                    tagColor = if ((s.yoyChangeBps ?: 0) >= 0) LocalFinancialColors.current.income else MaterialTheme.colorScheme.error,
                    note = "1 April ${fy.startYear} to 31 March ${fy.startYear + 1}, by the day the money arrived.",
                    figures = listOf(
                        "Net salary" to MoneyFormatter.formatPaise(s.totalNetSalaryReceivedPaise, m),
                        "Other income" to MoneyFormatter.formatPaise(s.totalCashReceivedPaise - s.totalNetSalaryReceivedPaise, m)
                    )
                )
            }
        }
        if (!s.hasData) {
            item { Note("Nothing is recorded for ${fy.label}.", Modifier.padding(vertical = 24.dp)) }
            return@PageList
        }
        item {
            StitchSectionHeader("Income", Modifier.padding(top = 20.dp))
            StitchHairline()
            StitchKeyValue("Net salary received", s.totalNetSalaryReceivedPaise, m)
            StitchKeyValue("Bonus and side income", s.totalVariableAndBonusPaise, m)
            StitchKeyValue("Refunds and reimbursements", s.totalReimbursementsPaise, m)
            StitchKeyValue("Other income", s.totalOtherIncomePaise, m)
            if (s.totalExpectedPendingPaise > 0L) StitchKeyValue("Expected, not received", s.totalExpectedPendingPaise, m)
        }
        item {
            StitchSectionHeader("Payslips, PF and pension", Modifier.padding(top = 20.dp))
            Note("By the month worked. These amounts are not added to the income above.", Modifier.padding(bottom = 8.dp))
            StitchHairline()
            if (s.hasPayslipGrossData) LinkRow("Gross salary and deductions", "Gross ${MoneyFormatter.formatPaise(s.totalGrossSalaryPaise, m)} · Deductions ${MoneyFormatter.formatPaise(s.totalDeductionsPaise, m)}") { go("history") }
            LinkRow("Payslips", yearTotals(fy, d.months).let { "${it.slips} of ${it.months} months saved" }) { go("library") }
            StitchKeyValue("Employee EPF", s.totalEmployeeEpfPaise, m)
            StitchKeyValue("Employer EPF", s.totalEmployerEpfPaise, m)
            StitchKeyValue("EPS (pension)", s.totalEpsPaise, m)
            if (s.hasEstimatedEpfValues) Note("Includes months marked as estimated.", Modifier.padding(vertical = 8.dp))
            LinkRow("Annual PF summary", fy.label) { go("epfAnnual") }
        }
        item {
            StitchSectionHeader("Month by month", Modifier.padding(top = 20.dp))
            StitchHairline()
            s.monthlyBreakdown.filter { it.totalCashReceivedPaise > 0L || it.expectedIncomePaise > 0L }.reversed().forEach { b ->
                StitchListRow(
                    title = monthName(b.monthKey),
                    supporting = "Salary ${MoneyFormatter.formatPaise(b.actualNetSalaryPaise, m)} · Other ${MoneyFormatter.formatPaise(b.totalCashReceivedPaise - b.actualNetSalaryPaise, m)}" +
                        if (b.expectedIncomePaise > 0L) " · Expected ${MoneyFormatter.formatPaise(b.expectedIncomePaise, m)}" else "",
                    showBottomDivider = true,
                    trailing = { StitchAmount(b.totalCashReceivedPaise, m) }
                )
            }
        }
    }
}

@Composable
internal fun IncomeAnalyticsPage(d: SalaryData, go: (String) -> Unit) {
    val m = d.masked
    val all = twoYearsOfMonths(d)
    val at = all.indexOfFirst { it.monthKey == d.currentMonth }
    val now = all[at]
    val before = all.getOrNull(at - 1)?.takeIf { it.totalCashReceivedPaise > 0L }
    val salary = d.months.firstOrNull { it.netPaise != null }
    PageList("income_analytics_page") {
        item {
            Band(
                "Received in ${monthName(now.monthKey)}", now.totalCashReceivedPaise, m,
                tag = before?.takeIf { !m }?.let { "${SalaryEngine.formatBpsPercent(SalaryEngine.computeChangeBps(it.totalCashReceivedPaise, now.totalCashReceivedPaise))} vs ${monthName(it.monthKey).take(3)}" },
                tagColor = MaterialTheme.colorScheme.onSurfaceVariant,
                figures = listOf(
                    "Salary" to MoneyFormatter.formatPaise(now.actualNetSalaryPaise, m),
                    "Additional income" to MoneyFormatter.formatPaise(now.totalCashReceivedPaise - now.actualNetSalaryPaise, m)
                )
            )
        }
        if (salary != null) item {
            StitchSectionHeader("Latest salary · ${monthName(salary.key)}", Modifier.padding(top = 20.dp), actionLabel = "Details", onActionClick = { go("month:${salary.key}") })
            StitchHairline()
            salary.grossPaise?.let { StitchKeyValue("Gross salary", it, m) }
            salary.deductionsPaise?.let { StitchKeyValue("Deductions", it, m) }
            salary.netPaise?.let { StitchKeyValue("Take-home", it, m) }
            salary.employerEpfPaise?.let { StitchKeyValue("Employer EPF (not take-home)", it, m) }
            salary.epsPaise?.let { StitchKeyValue("EPS pension (not take-home)", it, m) }
        }
        item {
            StitchSectionHeader("Last 6 months", Modifier.padding(top = 20.dp))
            StitchHairline()
            all.subList((at - 5).coerceAtLeast(0), at + 1).reversed().forEach { StitchKeyValue(monthName(it.monthKey), it.totalCashReceivedPaise, m) }
            LinkRow("Salary trends", "Gross and take-home by year") { go("history") }
            LinkRow("Annual summary", d.currentYear.label) { go("annual") }
        }
    }
}

/** This and last financial year's months in order. */
private fun twoYearsOfMonths(d: SalaryData) = d.year(d.currentYear.previous).monthlyBreakdown + d.year(d.currentYear).monthlyBreakdown
