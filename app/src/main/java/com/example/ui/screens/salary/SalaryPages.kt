package com.example.ui.screens.salary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.SalaryRecordEntity
import com.example.domain.engine.FinancialYear
import com.example.domain.engine.SalaryCalculator
import com.example.domain.engine.SalaryComponentGroup
import com.example.domain.engine.SalaryComponentPeriod
import com.example.domain.engine.SalaryEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchChoiceTile
import com.example.ui.components.StitchDot
import com.example.ui.components.StitchDropdownField
import com.example.ui.components.StitchFigure
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchProgressTrack
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.components.largeText
import com.example.ui.theme.LocalFinancialColors

@Composable
internal fun PageList(tag: String, modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) = LazyColumn(
    modifier = modifier.fillMaxSize().testTag(tag),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
    content = content
)

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, style = StitchTextStyles.bodySm, color = color, modifier = modifier)

/** The large figure at the top of a page, with supporting figures under it. */
@Composable
internal fun Band(
    label: String,
    paise: Long?,
    masked: Boolean,
    tag: String? = null,
    tagColor: Color = LocalFinancialColors.current.income,
    note: String? = null,
    figures: List<Pair<String, String>> = emptyList()
) = StitchTonalBand {
    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (paise != null) StitchAmount(paise, masked, modifier = Modifier.weight(1f), style = StitchTextStyles.displayMobile, absolute = true)
            else Text("Not recorded", style = StitchTextStyles.headlineMd, modifier = Modifier.weight(1f))
            tag?.let { StitchTag(it, tagColor) }
        }
        note?.let { Note(it) }
        val perRow = if (largeText()) 1 else 2
        figures.chunked(perRow).forEach { pair ->
            StitchHairline(modifier = Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (l, v) -> StitchFigure(l, v, Modifier.weight(1f)) }
                if (pair.size < perRow) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun LinkRow(title: String, supporting: String? = null, tag: String? = null, onClick: () -> Unit) = StitchListRow(
    title = title, supporting = supporting, onClick = onClick, showBottomDivider = true, modifier = Modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier),
    trailing = { StitchChevron() }
)

/** April–March tabs, newest first. */
@Composable
internal fun YearTabs(years: List<FinancialYear>, selected: FinancialYear, onSelect: (FinancialYear) -> Unit) = StitchUnderlineTabs(
    tabs = years.map { StitchTab(it.label, "fy_${it.startYear}") },
    selectedIndex = years.indexOf(selected).coerceAtLeast(0),
    onSelect = { onSelect(years[it]) }
)

/** The chosen year survives rotation; the newest is the default. */
@Composable
internal fun rememberYear(years: List<FinancialYear>): Pair<FinancialYear, (FinancialYear) -> Unit> {
    var start by rememberSaveable { mutableIntStateOf(years.first().startYear) }
    return (years.firstOrNull { it.startYear == start } ?: years.first()) to { start = it.startYear }
}

@Composable
internal fun statusColor(month: SalaryMonth): Color = when {
    !month.needsReview -> LocalFinancialColors.current.income
    month.credits.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.error
}

internal fun statusText(month: SalaryMonth): String = if (month.confirmed) "Checked by you" else month.rec.status.label

@Composable
internal fun SalaryOverviewPage(d: SalaryData, go: (String) -> Unit, onConfigure: () -> Unit) {
    val m = d.masked
    fun money(paise: Long?) = paise?.let { MoneyFormatter.formatPaise(it, m) } ?: "Not recorded"
    PageList("salary_overview") {
        val latest = d.months.firstOrNull { it.netPaise != null }
        if (latest == null && d.currentRecord == null) item {
            EmptyStateCard(
                icon = Icons.Filled.Work,
                title = "Set up your salary",
                subtitle = "Add your employer and pay, or import a payslip. OpenFinance then compares each month's payslip with your bank credit.",
                primaryActionLabel = "Add salary",
                onPrimaryAction = onConfigure,
                secondaryActionLabel = "Go to payslips",
                onSecondaryAction = { go("payslips") }
            )
        } else item {
            val totals = yearTotals(d.currentYear, d.months)
            if (latest != null) {
                val credit = latest.credits.firstOrNull()
                Band(
                    label = "${monthName(latest.key).substringBefore(' ')} take-home",
                    paise = latest.netPaise, masked = m,
                    tag = statusText(latest), tagColor = statusColor(latest),
                    note = listOfNotNull(
                        latest.slip?.employerName?.ifBlank { null } ?: latest.record?.employerName,
                        credit?.let { c -> "credited ${DateUtils.formatDayMonth(c.timestampMillis)}" + (d.accountName(c.accountId)?.let { " to $it" } ?: "") } ?: "no bank credit yet"
                    ).joinToString(" · "),
                    figures = listOf("Gross" to money(latest.grossPaise), "Deductions" to money(latest.deductionsPaise), "${d.currentYear.label} take-home" to money(totals.net), "Payslips" to "${totals.slips} of ${totals.months} months")
                )
            } else d.currentRecord?.let {
                Band(
                    label = "Expected monthly take-home", paise = it.actualInHandPaise, masked = m,
                    note = "From your salary setup at ${it.employerName}. No payslip or salary credit is recorded yet.",
                    figures = listOf("Gross" to money(it.monthlyGrossPaise), "Yearly CTC" to money(it.annualCtcPaise))
                )
            }
        }
        if (latest != null) item {
            val previous = d.months.firstOrNull { it.key < latest.key && it.netPaise != null }
            StitchSectionHeader(monthName(latest.key), Modifier.padding(top = 20.dp), actionLabel = "Compare months", onActionClick = { go("compare") })
            StitchHairline()
            Row(modifier = Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StitchFigure(
                    previous?.let { "vs ${monthName(it.key)}" } ?: "vs previous month",
                    previous?.let { MoneyFormatter.formatPaise(latest.netPaise!! - it.netPaise!!, m, showPlusSign = true) } ?: "No earlier month",
                    Modifier.weight(1f)
                )
                StitchFigure("Employer EPF, not in take-home", money(latest.employerEpfPaise), Modifier.weight(1f))
            }
            StitchHairline()
        }
        item {
            StitchSectionHeader("Explore & manage", Modifier.padding(top = 20.dp))
            StitchHairline()
            latest?.let { LinkRow("Monthly salary details", "Pay, deductions and employer PF", "salary_month") { go("month:${it.key}") } }
            LinkRow("Payslips & documents", d.missingSlips.size.let { if (it == 0) "${d.months.count { s -> s.hasSlip }} saved" else "$it month${if (it == 1) "" else "s"} without a payslip" }, "salary_payslips") { go("payslips") }
            val review = d.months.count { it.needsReview && it.key in d.currentYear }
            LinkRow("Salary reconciliation", if (review == 0) "Nothing to review" else "$review month${if (review == 1) "" else "s"} to review", "salary_reconcile") { go("reconcile") }
            LinkRow("Provident fund (EPF & EPS)", d.pfBalance?.let { "Worked-out balance ${money(it.totalPaise)}" } ?: "Contributions, opening balance and pension", "salary_epf") { go("epf") }
            LinkRow("Income sources", if (d.sources.isEmpty()) "Freelance, rent, interest and more" else "${d.sources.count { !it.isArchived }} active", "salary_income") { go("income") }
            LinkRow("Salary history", "Year by year, gross and take-home", "salary_history") { go("history") }
            LinkRow("Salary structure & CTC", d.currentRecord?.let { "${money(it.annualCtcPaise)} a year" } ?: "Not set up", "salary_structure") { if (d.currentRecord != null) go("structure") else onConfigure() }
            if (d.records.isNotEmpty()) LinkRow("Salary revisions", "${d.records.size} recorded", "salary_revisions") { go("revisions") }
            LinkRow("Annual summary", d.currentYear.label, "salary_annual") { go("annual") }
        }
        val credits = d.months.flatMap { month -> month.credits.map { it to month } }.sortedByDescending { it.first.timestampMillis }.take(5)
        if (credits.isNotEmpty()) item {
            StitchSectionHeader("Recent credits", Modifier.padding(top = 20.dp))
            StitchHairline()
            credits.forEach { (tx, month) ->
                StitchListRow(
                    title = tx.merchant.ifBlank { "Salary" },
                    supporting = listOfNotNull(creditDate(tx), d.accountName(tx.accountId), statusText(month)).joinToString(" · "),
                    onClick = { go("match:${month.key}") }, showBottomDivider = true,
                    trailing = { StitchAmount(tx.amountPaise, m, showPlusForPositive = true) }
                )
            }
        }
    }
}

@Composable
internal fun SalaryHistoryPage(d: SalaryData, go: (String) -> Unit) {
    val years = FinancialYear.available(d.months.map { it.key }, d.now)
    val (fy, select) = rememberYear(years)
    val months = d.months.filter { it.key in fy }
    val t = yearTotals(fy, d.months)
    PageList("salary_history_page") {
        item { YearTabs(years, fy, select) }
        item {
            Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Band(
                    "${fy.label} take-home", t.net, d.masked, note = "Adds up ${t.months} month${if (t.months == 1) "" else "s"} worked, from payslips or bank credits.",
                    figures = listOf("Gross on payslips" to MoneyFormatter.formatPaise(t.gross, d.masked), "Deductions" to MoneyFormatter.formatPaise(t.deductions, d.masked))
                )
                val charted = months.filter { it.grossPaise != null && it.netPaise != null }.take(6).reversed()
                if (charted.size > 1) {
                    StitchSectionHeader("Gross and take-home")
                    StitchTonalBand { GrossNetBars(charted, d.masked, Modifier.padding(20.dp)) }
                }
            }
        }
        item {
            StitchSectionHeader("Timeline", Modifier.padding(top = 20.dp))
            StitchHairline()
            if (months.isEmpty()) Note("No payslip or salary credit is recorded for ${fy.label}.", Modifier.padding(vertical = 16.dp))
            months.forEach { month ->
                StitchListRow(
                    title = monthName(month.key),
                    supporting = listOfNotNull(
                        month.rec.payslipGrossPaise?.let { "Gross ${MoneyFormatter.formatPaise(it, d.masked)}" },
                        if (month.hasSlip) "Payslip saved" else "Payslip missing"
                    ).joinToString(" · "),
                    onClick = { go("month:${month.key}") }, showBottomDivider = true,
                    trailing = { month.netPaise?.let { StitchAmount(it, d.masked) } ?: StitchChevron() }
                )
            }
        }
    }
}

@Composable
private fun GrossNetBars(months: List<SalaryMonth>, masked: Boolean, modifier: Modifier) {
    val gross = MaterialTheme.colorScheme.outline
    val net = MaterialTheme.colorScheme.primary
    val max = months.maxOf { maxOf(it.grossPaise!!, it.netPaise!!) }.coerceAtLeast(1L)
    val description = if (masked) "Gross and take-home chart, amounts hidden" else months.joinToString("; ") {
        "${monthName(it.key)}: gross ${MoneyFormatter.formatCompactPaise(it.grossPaise!!)}, take-home ${MoneyFormatter.formatCompactPaise(it.netPaise!!)}"
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = description }) {
            if (masked) return@Canvas // Bar heights would give hidden amounts away.
            val slot = size.width / months.size
            val bar = minOf(slot * 0.3f, 22.dp.toPx())
            months.forEachIndexed { i, month ->
                listOf(month.grossPaise!! to gross, month.netPaise!! to net).forEachIndexed { k, (paise, color) ->
                    val h = size.height * paise / max
                    drawRoundRect(color, Offset(slot * i + slot / 2 + (k - 1) * (bar + 2.dp.toPx()), size.height - h), Size(bar, h), CornerRadius(3.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            months.forEach { Text(monthName(it.key).take(3), style = StitchTextStyles.monoSm, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StitchDot(gross); Note("Gross"); Spacer(Modifier.width(8.dp)); StitchDot(net); Note("Take-home")
        }
    }
}

@Composable
internal fun SalaryMonthPage(key: String, d: SalaryData, go: (String) -> Unit, replace: (String) -> Unit) {
    val month = d.months.firstOrNull { it.key == key } ?: return MissingPage()
    val at = d.months.indexOf(month)
    val nearby = d.months.subList((at - 1).coerceAtLeast(0), (at + 3).coerceAtMost(d.months.size))
    PageList("salary_month_page") {
        item {
            StitchUnderlineTabs(nearby.map { StitchTab(DateUtils.formatShortMonth(it.key), "month_${it.key}") }, nearby.indexOf(month), { replace("month:${nearby[it].key}") })
            Spacer(Modifier.height(16.dp))
            Band(
                "Take-home · ${monthName(key)}", month.netPaise, d.masked, tag = statusText(month), tagColor = statusColor(month),
                note = if (month.rec.payslipNetPaise != null) "Net salary on the payslip" else if (month.netPaise != null) "From the bank credit; no payslip yet" else null,
                figures = listOf(
                    "Bank credit" to if (month.credits.isEmpty()) "None yet" else MoneyFormatter.formatPaise(month.rec.actualBankTotalPaise, d.masked),
                    "Credited on" to (month.credits.firstOrNull()?.let(::creditDate) ?: "—")
                )
            )
        }
        item { MonthFigures(month, d) }
        val components = month.record?.let { SalaryEngine.decodeComponents(it.componentsJson) }.orEmpty().filter { it.isRecurring && it.period != SalaryComponentPeriod.ONE_TIME }
        if (components.isNotEmpty()) item {
            StitchSectionHeader("Your salary structure then", Modifier.padding(top = 20.dp), actionLabel = "Structure", onActionClick = { go("structure:${month.record!!.id}") })
            Note("Monthly amounts from your setup, not read from the payslip.", Modifier.padding(bottom = 8.dp))
            StitchHairline()
            components.forEach { StitchKeyValue(it.name, SalaryEngine.monthlyEquivalentPaise(it), d.masked) }
        }
        item {
            Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (month.hasSlip) StitchPillButton("View payslip", { go("payslip:${month.key}") }, Modifier.fillMaxWidth())
                StitchPillButton(
                    "Inspect bank credit match", { go("match:${month.key}") }, Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/** Gross, deductions and employer contributions as separate groups. Shared by the month and payslip pages. */
@Composable
internal fun MonthFigures(month: SalaryMonth, d: SalaryData) = Column {
    val m = d.masked
    val slip = month.slip
    @Composable
    fun row(label: String, paise: Long?) { if (paise != null) StitchKeyValue(label, paise, m) }
    StitchSectionHeader("Earnings", Modifier.padding(top = 20.dp))
    StitchHairline()
    StitchKeyValue(if (month.rec.payslipGrossPaise != null) "Gross on payslip" else "Gross from salary setup", month.grossPaise?.let { MoneyFormatter.formatPaise(it, m) } ?: "Not recorded")
    row("of which variable pay", slip?.variablePaise)
    row("of which bonus", slip?.bonusPaise)
    row("Reimbursement", slip?.reimbursementPaise)
    StitchSectionHeader("Employee deductions", Modifier.padding(top = 20.dp))
    StitchHairline()
    StitchKeyValue("Total deductions", month.deductionsPaise?.let { MoneyFormatter.formatPaise(it, m) } ?: "Not recorded")
    row("of which Employee EPF", month.employeeEpfPaise)
    StitchSectionHeader("Employer contributions", Modifier.padding(top = 20.dp))
    StitchHairline()
    StitchKeyValue("Employer EPF", month.employerEpfPaise?.let { MoneyFormatter.formatPaise(it, m) } ?: "Not recorded")
    StitchKeyValue("EPS (pension)", month.epsPaise?.let { MoneyFormatter.formatPaise(it, m) } ?: "Not recorded")
    Note("Paid by the employer into your PF and pension. Not part of take-home.", Modifier.padding(top = 8.dp))
}

@Composable
internal fun MissingPage() = PageList("missing_page") { item { Note("This record is no longer available.", Modifier.padding(vertical = 24.dp)) } }

/** Two months side by side. [payslipsOnly] limits the choice to months with a saved payslip. */
@Composable
internal fun ComparePage(d: SalaryData, payslipsOnly: Boolean) {
    val options = d.months.filter { if (payslipsOnly) it.hasSlip else it.netPaise != null }
    var baseKey by rememberSaveable { mutableStateOf(options.getOrNull(1)?.key) }
    var currentKey by rememberSaveable { mutableStateOf(options.firstOrNull()?.key) }
    val base = options.firstOrNull { it.key == baseKey }
    val current = options.firstOrNull { it.key == currentKey }
    PageList("compare_page") {
        if (options.size < 2) {
            item { Note(if (payslipsOnly) "Save payslips for two months to compare them." else "Two months with pay are needed to compare.", Modifier.padding(vertical = 24.dp)) }
            return@PageList
        }
        item {
            val choices = options.map { it.key to monthName(it.key) }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StitchDropdownField("Earlier month", choices, baseKey.orEmpty(), { baseKey = it }, Modifier.weight(1f))
                StitchDropdownField("Later month", choices, currentKey.orEmpty(), { currentKey = it }, Modifier.weight(1f))
            }
        }
        if (base == null || current == null) return@PageList
        item {
            val change = current.netPaise?.let { c -> base.netPaise?.let { b -> c - b } }
            Column(Modifier.padding(top = 16.dp)) {
                StitchTonalBand {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Take-home change", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (change != null) StitchAmount(change, d.masked, style = StitchTextStyles.displayMobile, showPlusForPositive = true)
                        else Text("Not recorded", style = StitchTextStyles.headlineMd)
                        if (change != null && !d.masked) Note(
                            "${MoneyFormatter.formatPaise(base.netPaise!!)} in ${monthName(base.key)}, ${MoneyFormatter.formatPaise(current.netPaise!!)} in ${monthName(current.key)}" +
                                " (${SalaryEngine.formatBpsPercent(SalaryEngine.computeChangeBps(base.netPaise!!, current.netPaise!!))})"
                        )
                    }
                }
                StitchSectionHeader("Line by line", Modifier.padding(top = 20.dp))
                StitchHairline()
                listOf<Triple<String, Long?, Long?>>(
                    Triple("Gross", base.grossPaise, current.grossPaise),
                    Triple("Employee deductions", base.deductionsPaise, current.deductionsPaise),
                    Triple("Employee EPF", base.employeeEpfPaise, current.employeeEpfPaise),
                    Triple("Employer EPF", base.employerEpfPaise, current.employerEpfPaise),
                    Triple("EPS (pension)", base.epsPaise, current.epsPaise),
                    Triple("Variable pay and bonus", base.slip?.let { sumOrNull(it.variablePaise, it.bonusPaise) }, current.slip?.let { sumOrNull(it.variablePaise, it.bonusPaise) })
                ).forEach { (label, a, b) ->
                    if (a != null || b != null) StitchListRow(
                        title = label,
                        supporting = "${a?.let { MoneyFormatter.formatPaise(it, d.masked) } ?: "Not recorded"} to ${b?.let { MoneyFormatter.formatPaise(it, d.masked) } ?: "not recorded"}",
                        showBottomDivider = true,
                        trailing = { if (a != null && b != null) Text(MoneyFormatter.formatPaise(b - a, d.masked, showPlusSign = true), style = StitchTextStyles.titleMd) }
                    )
                }
            }
        }
    }
}

private fun sumOrNull(a: Long?, b: Long?): Long? = if (a == null && b == null) null else (a ?: 0L) + (b ?: 0L)

@Composable
internal fun SalaryStructurePage(
    record: SalaryRecordEntity?,
    d: SalaryData,
    onEdit: (SalaryRecordEntity) -> Unit,
    onRevise: () -> Unit,
    onArchive: (SalaryRecordEntity) -> Unit,
    onDelete: (SalaryRecordEntity) -> Unit
) {
    record ?: return MissingPage()
    val m = d.masked
    val fin = LocalFinancialColors.current
    val components = SalaryEngine.decodeComponents(record.componentsJson)
    val colors = MaterialTheme.colorScheme
    PageList("salary_structure_page") {
        item {
            val monthly = record.annualCtcPaise / 12
            val parts = listOf(
                Triple("Take-home", record.actualInHandPaise, colors.primary),
                Triple("Tax and other deductions", record.deductionsPaise, fin.expense),
                Triple("Employee EPF", record.employeeEpf(), colors.tertiary),
                Triple("Employer EPF", record.employerEpfPaise, colors.outline),
                Triple("EPS (pension)", record.epsPaise, colors.onSurfaceVariant)
            ).filter { it.second > 0L }
            val total = parts.sumOf { it.second }.coerceAtLeast(1L)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${record.employerName} · ${record.designation}" + if (record.isArchived) " · Archived" else "", style = StitchTextStyles.titleMd)
                Note("From ${DateUtils.formatShortDate(record.effectiveDateMillis)} · paid around day ${record.payDayOfMonth} of the ${if (record.paidInSameMonth) "same" else "next"} month")
                Text("CTC per month", style = StitchTextStyles.labelMd, color = colors.onSurfaceVariant)
                StitchAmount(monthly, m, style = StitchTextStyles.displayMobile)
                Note("${MoneyFormatter.formatPaise(record.annualCtcPaise, m)} a year. CTC includes employer contributions and variable pay, so it is more than what reaches your bank.")
                Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!m) parts.forEach { (_, paise, color) -> Spacer(Modifier.weight(paise.toFloat() / total).height(10.dp).background(color)) }
                }
                Column {
                    parts.forEach { (label, paise, color) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StitchDot(color)
                            Text(label, style = StitchTextStyles.bodyMd, modifier = Modifier.weight(1f))
                            if (!m) StitchTag(percent(paise, total), colors.onSurfaceVariant)
                            StitchAmount(paise, m)
                        }
                        StitchHairline()
                    }
                }
            }
        }
        val earnings = components.filter { it.kind.group == SalaryComponentGroup.EARNING }
        val recurring = earnings.filter { it.isRecurring && it.period != SalaryComponentPeriod.ONE_TIME }
        if (recurring.isNotEmpty()) item {
            val gross = recurring.sumOf(SalaryEngine::monthlyEquivalentPaise).coerceAtLeast(1L)
            StitchSectionHeader("Monthly gross", Modifier.padding(top = 20.dp))
            StitchKeyValue("Total", gross, m)
            recurring.sortedByDescending(SalaryEngine::monthlyEquivalentPaise).forEach { c ->
                val paise = SalaryEngine.monthlyEquivalentPaise(c)
                Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text(c.name + (if (!m) " (${percent(paise, gross)})" else "") + if (c.isFixed) "" else " · variable", style = StitchTextStyles.bodyMd, modifier = Modifier.weight(1f))
                        StitchAmount(paise, m)
                    }
                    if (!m) StitchProgressTrack(paise.toFloat() / gross)
                }
            }
        } else item {
            StitchSectionHeader("Monthly gross", Modifier.padding(top = 20.dp))
            StitchHairline()
            StitchKeyValue("Gross", record.monthlyGrossPaise, m)
            StitchKeyValue("Variable pay a year", record.variableCompensationPaise, m)
            Note("Edit this record to split it into basic, HRA and other components.", Modifier.padding(top = 8.dp))
        }
        val oneTime = earnings - recurring.toSet()
        if (oneTime.isNotEmpty()) item {
            StitchSectionHeader("One-time pay", Modifier.padding(top = 20.dp))
            Note("Counted once in the yearly CTC, never in monthly pay.", Modifier.padding(bottom = 8.dp))
            StitchHairline()
            oneTime.forEach { StitchKeyValue(it.name, it.amountPaise, m) }
        }
        if (!record.isArchived && record.annualCtcPaise > 0L) item { Projection(record, m) }
        item {
            Column(Modifier.padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StitchPillButton("Edit salary structure", { onEdit(record) }, Modifier.fillMaxWidth().testTag("salary_edit"))
                StitchPillButton("Add a revision", onRevise, Modifier.fillMaxWidth().testTag("salary_revise"), containerColor = colors.surfaceContainerHigh, contentColor = colors.onSurface)
                com.example.ui.components.StitchTextAction(if (record.isArchived) "Reactivate" else "Archive", { onArchive(record) })
                com.example.ui.components.StitchTextAction("Delete record", { onDelete(record) }, color = colors.error)
            }
        }
    }
}

private fun percent(part: Long, whole: Long): String = SalaryEngine.formatBpsPercent(SalaryEngine.divideRoundHalfUp(part * 10_000L, whole).toInt()).removePrefix("+")

@Composable
private fun Projection(record: SalaryRecordEntity, masked: Boolean) {
    var growth by rememberSaveable { mutableIntStateOf(10) }
    StitchSectionHeader("If your CTC grows", Modifier.padding(top = 20.dp))
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(5, 8, 10, 15).forEach { g -> StitchChoiceTile("$g% a year", growth == g, { growth = g }, Modifier.weight(1f)) }
    }
    SalaryCalculator.projectFutureCompensation(record, growth, years = 3).forEach {
        StitchKeyValue("In ${it.yearIndex} year${if (it.yearIndex == 1) "" else "s"}", "${MoneyFormatter.formatPaise(it.projectedAnnualCtcPaise / 100 * 100, masked)} CTC")
    }
    Note("An estimate from one growth rate, not a forecast.", Modifier.padding(top = 8.dp))
}

@Composable
internal fun SalaryRevisionsPage(d: SalaryData, go: (String) -> Unit) = PageList("salary_revisions_page") {
    val records = d.records.sortedByDescending { it.effectiveDateMillis }
    item { StitchHairline() }
    records.forEachIndexed { i, record ->
        item(key = record.id) {
            val before = records.getOrNull(i + 1)
            val delta = before?.takeIf { it.annualCtcPaise > 0L }?.let { SalaryEngine.formatBpsPercent(SalaryEngine.computeChangeBps(it.annualCtcPaise, record.annualCtcPaise)) }
            StitchListRow(
                title = "${record.employerName} · ${record.designation}",
                supporting = listOfNotNull(
                    "From ${DateUtils.formatShortDate(record.effectiveDateMillis)}",
                    if (record.isArchived) "Archived" else if (record.id == d.currentRecord?.id) "Current" else null,
                    delta?.let { "$it CTC" }, "Take-home ${MoneyFormatter.formatPaise(record.actualInHandPaise, d.masked)}"
                ).joinToString(" · "),
                onClick = { go("structure:${record.id}") }, showBottomDivider = true,
                trailing = { StitchAmount(record.annualCtcPaise, d.masked, compact = true) }
            )
        }
    }
}
