package com.example.ui.screens.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.domain.engine.AccountInterestEstimate
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.HealthMetricScore
import com.example.domain.engine.InvestmentEngine
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.LoanEngine
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchTrendLine
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.components.shortLabel
import com.example.ui.screens.data.Lead
import com.example.ui.screens.data.MainButton
import com.example.ui.screens.data.QuietButton
import com.example.ui.screens.planning.isRunning
import com.example.ui.screens.planning.repaidPercent
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note
import com.example.ui.screens.salary.PageList
import com.example.ui.theme.LocalFinancialColors
import java.util.Locale

private const val WORKED_BACK = "Earlier months are worked back from your income and spending. PF contributions, loan principal and changes in value are not known month by month, so they are not shown."

// Net worth

@Composable
internal fun NetWorthPage(s: InsightsUiState, onShift: (Int) -> Unit, go: (String) -> Unit) {
    var range by rememberSaveable { mutableIntStateOf(0) }
    val masked = s.prefs.hideBalances; val fin = LocalFinancialColors.current; val nw = s.netWorthBreakdown
    val history = s.netWorthHistory; val now = history.last(); val back = listOf(1, 6, 12)[range]
    val then = history.getOrNull(history.size - 1 - back)
    val today = s.selectedMonthKey >= DateUtils.currentMonthKey()
    val month = AccountingEngine.computeMonthlyCashFlow(s.selectedMonthKey, s.transactions)
    PageList("net_worth_page") {
        item { MonthLine(if (today) "As of ${DateUtils.formatShortDate(System.currentTimeMillis())}" else "End of ${DateUtils.formatMonthLabel(s.selectedMonthKey)}, worked back", onShift, listOf("1M", "6M", "1Y"), range) { range = it } }
        item {
            val worth = if (today) nw.netWorthPaise else now.netWorthPaise
            val change = then?.let { worth - it.netWorthPaise }
            FigureBand("Total net worth", MoneyFormatter.formatPaise(worth, masked), color = if (!masked && worth < 0) fin.expense else MaterialTheme.colorScheme.onSurface,
                tag = if (masked) null else change?.let { "${signed(it, false)} vs ${shortMonth(then.monthKey)} ${then.monthKey.take(4)}" } ?: "No records from $back ${if (back == 1) "month" else "months"} earlier", tagColor = if (change == null) MaterialTheme.colorScheme.onSurfaceVariant else if (change < 0) fin.expense else fin.income,
                figures = if (today) listOf(Triple("Bank and cash", MoneyFormatter.formatPaise(nw.liquidBankAndCashPaise, masked), null), Triple("Total assets", MoneyFormatter.formatPaise(nw.totalAssetsPaise, masked), null), Triple("Liabilities", MoneyFormatter.formatPaise(nw.totalLiabilitiesPaise, masked), fin.credit)) else emptyList())
        }
        val shown = history.takeLast(if (range == 2) 13 else 6)
        item { StitchSectionHeader(if (range == 2) "One-year trajectory" else "6-month trajectory", Modifier.padding(top = 16.dp), "History") { go("worthHistory") } }
        item {
            StitchTonalBand {
                Column(Modifier.padding(16.dp)) {
                    if (shown.size < 2) Note("A line appears once there are records from two months.")
                    else {
                        StitchTrendLine(shown.map { it.netWorthPaise }, masked, "Net worth: " + shown.joinToString { "${it.label} ${MoneyFormatter.formatPaise(it.netWorthPaise)}" })
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) { shown.filterIndexed { i, _ -> shown.size <= 7 || i % 3 == 0 }.forEach { Text(it.label, style = StitchTextStyles.monoSm, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                    }
                }
            }
        }
        item { StitchSectionHeader("What changed in ${monthOnly(s.selectedMonthKey)}", Modifier.padding(top = 16.dp)); StitchHairline() }
        item { StitchKeyValue("Income", signed(month.incomePaise, masked), fin.income) }
        item { StitchKeyValue("Spending", signed(-month.expensePaise, masked), fin.expense) }
        item { StitchKeyValue("Change", signed(month.savingsPaise, masked), if (month.savingsPaise < 0) fin.expense else fin.income) }
        item { Note(WORKED_BACK, Modifier.padding(top = 12.dp)) }
        item { MainButton("Inspect assets & liabilities", "worth_assets") { go("assets") }; Note("Savings goals and budgets mark money inside your accounts. They are never added again.", Modifier.padding(top = 12.dp)) }
    }
}

@Composable
internal fun NetWorthHistoryPage(s: InsightsUiState) {
    val fin = LocalFinancialColors.current
    PageList("worth_history_page") {
    val masked = s.prefs.hideBalances
    val year = s.financialYearTrend.map { it.monthKey }.toSet()
    val points = s.netWorthHistory; val fy = points.filter { it.monthKey in year }
    // Growth since the end of March, or since the first record if that is later.
    val from = points.getOrNull(points.indexOf(fy.firstOrNull()) - 1) ?: fy.firstOrNull(); val last = points.last()
    if (from != null && from != last) item {
        val growth = last.netWorthPaise - from.netWorthPaise
        FigureBand("Change since ${DateUtils.formatMonthLabel(from.monthKey)}", signed(growth, masked), color = if (masked) MaterialTheme.colorScheme.onSurfaceVariant else if (growth < 0) fin.expense else fin.income,
            tag = if (masked || from.netWorthPaise <= 0) null else String.format(Locale.US, "%+.1f%%", growth * 100.0 / from.netWorthPaise), tagColor = if (growth < 0) fin.expense else fin.income,
            figures = listOf(Triple(DateUtils.formatShortMonth(from.monthKey), MoneyFormatter.formatPaise(from.netWorthPaise, masked), null), Triple(DateUtils.formatShortMonth(last.monthKey), MoneyFormatter.formatPaise(last.netWorthPaise, masked), null)))
    }
    item { StitchSectionHeader("Month by month", Modifier.padding(top = 16.dp)); StitchHairline() }
    items(points.indices.reversed().toList()) { i ->
        val p = points[i]; val before = points.getOrNull(i - 1)
        StitchListRow(DateUtils.formatMonthLabel(p.monthKey), supporting = before?.let { "${signed(p.netWorthPaise - it.netWorthPaise, masked)} in the month" } ?: "First month with records", showBottomDivider = true, trailing = { StitchAmount(p.netWorthPaise, masked) })
    }
    item { Note(WORKED_BACK, Modifier.padding(top = 12.dp)) }
    }
}

@Composable
internal fun AssetsPage(s: InsightsUiState, go: (String) -> Unit, onAccount: (String) -> Unit, onPf: () -> Unit, onPlanning: (String) -> Unit, onIous: () -> Unit, onAdd: () -> Unit, onImportEpf: () -> Unit) {
    val masked = s.prefs.hideBalances; val fin = LocalFinancialColors.current; val nw = s.netWorthBreakdown; val colors = partColors()
    PageList("assets_page") {
        item {
            Row(Modifier.padding(bottom = 10.dp)) { Text("Total assets", style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)); StitchAmount(nw.totalAssetsPaise, masked) }
            ShareBar(nw.assetSlices.mapIndexed { i, x -> x.amountPaise to colors[i % colors.size] }, masked)
        }
        items(nw.assetSlices.indices.toList()) { i ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.example.ui.components.StitchDot(colors[i % colors.size]); Note(nw.assetSlices[i].label, Modifier.weight(1f)); Note(percent1(nw.assetSlices[i].amountPaise, nw.assetSlices.sumOf { it.amountPaise }))
            }
        }
        val (kept, cash) = s.accountSummaries.partition { it.account.type == AccountType.FIXED_DEPOSIT.name || it.account.type == AccountType.INVESTMENT.name }
        item { SumHeader("Available cash", nw.liquidBankAndCashPaise, masked) }
        if (cash.isEmpty()) item { Note("No accounts yet.", Modifier.padding(vertical = 12.dp)) }
        items(cash) { a -> StitchListRow(a.account.shortLabel(), supporting = typeLabel(a.account.type), onClick = { onAccount(a.account.id) }, showBottomDivider = true, trailing = { StitchAmount(a.balancePaise, masked); StitchChevron() }) }
        item { SumHeader("Investments & PF", nw.totalAssetsPaise - nw.liquidBankAndCashPaise - nw.lentReceivablesPaise, masked) }
        items(kept) { a -> StitchListRow(a.account.shortLabel(), supporting = typeLabel(a.account.type), onClick = { onAccount(a.account.id) }, showBottomDivider = true, trailing = { StitchAmount(a.balancePaise, masked); StitchChevron() }) }
        items(s.countedInvestments.groupBy { it.kind }.toList()) { (kind, list) ->
            val value = list.sumOf { InvestmentEngine.evaluateInvestment(it).currentValuePaise }
            val fromPage = list.any { it.id == InvestmentEngine.PF_PAGE_ID }
            StitchListRow(kindLabel(kind), supporting = if (fromPage) "Balance from your Provident fund page" else list.joinToString { it.name }, onClick = { if (fromPage) onPf() else go("holding:$kind") }, showBottomDivider = true, trailing = { StitchAmount(value, masked); StitchChevron() })
        }
        // Kept on purpose, but the PF page already counts this money.
        if (s.pfPageCounts && s.investmentValuations.any { it.investment.kind == InvestmentKind.EPF.name }) item { LinkRow("Older EPF entries", "Kept, but not added again", "assets_old_epf") { go("holding:${InvestmentKind.EPF.name}") } }
        item {
            QuietButton("Add an EPF entry", "assets_add", onAdd)
            if (s.investmentValuations.none { it.investment.kind == InvestmentKind.EPF.name }) QuietButton(if (BuildConfig.DIRECT) "Import EPF from salary or SMS" else "Import EPF from salary", "assets_import", onImportEpf)
        }
        if (nw.lentReceivablesPaise > 0) { item { SumHeader("Money lent", nw.lentReceivablesPaise, masked) }; item { LinkRow("People who owe you", "Money lent and not yet returned", "assets_lent", onIous) } }
        item { SumHeader("Liabilities", nw.totalLiabilitiesPaise, masked, fin.credit) }
        if (nw.totalLiabilitiesPaise == 0L) item { Note("Nothing owed.", Modifier.padding(vertical = 12.dp)) }
        items(s.loans.filter { it.paidInstallments < it.tenureMonths }) { l -> StitchListRow(l.name, supporting = "Principal outstanding · ${l.tenureMonths - l.paidInstallments} EMIs left", onClick = { onPlanning("LOANS:${l.id}") }, showBottomDivider = true, trailing = { StitchAmount(LoanEmiCalculator.effectiveOutstandingPaise(l), masked, color = fin.credit); StitchChevron() }) }
        items(s.cards.map { it to AccountingEngine.computeCreditCardSummary(it, s.transactions) }.filter { it.second.currentOutstandingPaise > 0 }) { (c, x) -> StitchListRow("${c.bankName} card ••${c.lastFourDigits}", supporting = "${x.utilizationPercent}% of the limit used", onClick = { onPlanning("CARDS:${c.id}") }, showBottomDivider = true, trailing = { StitchAmount(x.currentOutstandingPaise, masked, color = fin.credit); StitchChevron() }) }
        if (nw.borrowedPayablesPaise > 0) item { StitchListRow("Money borrowed", supporting = "People you owe", onClick = onIous, showBottomDivider = true, trailing = { StitchAmount(nw.borrowedPayablesPaise, masked, color = fin.credit); StitchChevron() }) }
        if (s.savingsInterestEstimates.isNotEmpty()) item { StitchSectionHeader("Bank interest", Modifier.padding(top = 16.dp)); StitchHairline(); LinkRow("Savings interest, estimated", "About ${MoneyFormatter.formatPaise(nw.annualSavingsInterestPaise, masked)} a year at today's balances", "assets_interest") { go("interest") } }
    }
}

private fun typeLabel(type: String) = runCatching { AccountType.valueOf(type).label }.getOrDefault("Account")
private fun kindLabel(kind: String) = runCatching { InvestmentKind.valueOf(kind).label }.getOrDefault("Investment")

@Composable
internal fun HoldingPage(kind: String, s: InsightsUiState, onEdit: (InvestmentEntity) -> Unit, onDelete: (InvestmentEntity) -> Unit) = PageList("holding_page") {
    val masked = s.prefs.hideBalances
    val held = s.investmentValuations.filter { it.investment.kind == kind }; val total = held.sumOf { it.currentValuePaise }
    val counted = !(s.pfPageCounts && kind == InvestmentKind.EPF.name)
    if (held.isEmpty()) { item { Note("Nothing recorded here any more.") }; return@PageList }
    item { FigureBand(kindLabel(kind), MoneyFormatter.formatPaise(total, masked), tag = if (counted) "${percent1(total, s.netWorthBreakdown.totalAssetsPaise)} of assets" else "Not counted", tagColor = MaterialTheme.colorScheme.onSurfaceVariant, note = if (counted) "Entered by you. Not linked to a broker or fund house." else "Net worth uses the balance on your Provident fund page. These entries are kept but not added again.") }
    item { StitchSectionHeader("Entries", Modifier.padding(top = 16.dp)); StitchHairline() }
    items(held, key = { it.investment.id }) { v ->
        val i = v.investment
        Column {
            StitchListRow(i.name, supporting = listOfNotNull(i.institution.ifBlank { null }, String.format(Locale.US, "%.2f%% a year", v.annualizedYieldBps / 100.0).takeIf { v.annualizedYieldBps > 0 }, "${signed(v.gainOrAccruedPaise, masked)} since start".takeIf { v.gainOrAccruedPaise != 0L }).joinToString(" · "), trailing = { StitchAmount(v.currentValuePaise, masked) })
            v.projectedMaturityPaise?.let { Note("At maturity, estimated: ${MoneyFormatter.formatPaise(it, masked)}") }
            Row { StitchTextAction("Edit", { onEdit(i) }, testTag = "holding_edit"); StitchTextAction("Delete", { onDelete(i) }, color = MaterialTheme.colorScheme.error, testTag = "holding_delete") }
            StitchHairline()
        }
    }
    item { StitchKeyValue("Last changed", DateUtils.formatShortDate(held.maxOf { it.investment.updatedAt })) }
}

@Composable
internal fun InterestPage(s: InsightsUiState, onRate: (AccountInterestEstimate) -> Unit) = PageList("interest_page") {
    val masked = s.prefs.hideBalances
    item { FigureBand("Interest in a year, estimated", MoneyFormatter.formatPaise(s.netWorthBreakdown.annualSavingsInterestPaise, masked), note = "From today's balances and the rates below. Your bank's own figure can differ.") }
    item { StitchSectionHeader("Accounts", Modifier.padding(top = 16.dp)); StitchHairline() }
    items(s.savingsInterestEstimates) { e -> StitchListRow(e.account.name, supporting = "About ${MoneyFormatter.formatPaise(e.estimatedQuarterlyInterestPaise, masked)} a quarter on ${MoneyFormatter.formatPaise(e.balancePaise, masked)}", onClick = { onRate(e) }, showBottomDivider = true, modifier = Modifier.testTag("interest_row"), trailing = { StitchTag(String.format(Locale.US, "%.2f%%", e.rateBps / 100.0), MaterialTheme.colorScheme.primary); StitchChevron() }) }
}

// Health

@Composable
private fun scoreColor(score: Int): Color = LocalFinancialColors.current.let { if (score >= 80) it.income else if (score >= 60) it.warning else it.expense }

@Composable
internal fun HealthPage(s: InsightsUiState, onShift: (Int) -> Unit, go: (String) -> Unit) = PageList("health_page") {
    val r = s.healthReport
    item { MonthLine(DateUtils.formatMonthLabel(s.selectedMonthKey), onShift) }
    if (!r.hasSufficientData) { item { Lead("Not enough records", "No score yet", "Add an account, a salary or some entries. OpenFinance shows no score rather than an invented one.") }; return@PageList }
    item { FigureBand("Local health indicator", "${r.overallScore} / 100", tag = r.gradeLabel, tagColor = scoreColor(r.overallScore), color = scoreColor(r.overallScore), note = "Weighted from ${r.metrics.size} parts: ${r.metrics.joinToString { "${it.title} (${it.weightPercent}%)" }}. Not a credit score and not professional advice.") }
    item { StitchSectionHeader("Key pillars", Modifier.padding(top = 16.dp), "Full breakdown") { go("healthDetails") }; StitchHairline() }
    items(r.metrics) { m: HealthMetricScore -> StitchListRow(m.title, supporting = m.valueLabel, onClick = { go("healthDetails") }, showBottomDivider = true, modifier = Modifier.testTag("health_pillar"), trailing = { StitchTag("${m.score}", scoreColor(m.score)) }) }
    val notes = s.intelligence?.dataQualityNotes.orEmpty()
    if (notes.isNotEmpty()) { item { StitchSectionHeader("Data limitations", Modifier.padding(top = 16.dp)); StitchHairline() }; items(notes) { Note(it, Modifier.padding(vertical = 10.dp)) } }
}

@Composable
internal fun HealthDetailsPage(s: InsightsUiState, go: (String) -> Unit, onPlanning: (String) -> Unit) = PageList("health_details_page") {
    val r = s.healthReport; val masked = s.prefs.hideBalances
    item { StitchSectionHeader("What the score is based on"); StitchHairline() }
    item { StitchKeyValue(if (r.hasSalaryRecord) "Take-home salary" else "Income this month", r.monthlySalaryBaselinePaise, masked) }
    item { StitchKeyValue("Spent this month", r.monthlyExpensesPaise, masked) }
    item { StitchKeyValue("EMIs each month", r.monthlyEmiPaise, masked) }
    item { StitchKeyValue("Card dues", r.totalCardDebtPaise, masked) }
    s.latestSalary?.let { item { StitchKeyValue("Yearly CTC", it.annualCtcPaise, masked) }; item { StitchKeyValue("Monthly gross", it.monthlyGrossPaise, masked) }; item { StitchKeyValue("PF and deductions", it.pfContributionPaise + it.deductionsPaise, masked) } }
    item { StitchSectionHeader("Each part", Modifier.padding(top = 16.dp)); StitchHairline() }
    items(r.metrics) { m ->
        Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row { Text(m.title, style = StitchTextStyles.titleMd, modifier = Modifier.weight(1f)); StitchTag("${m.score} / 100", scoreColor(m.score)) }
            Note("${m.valueLabel} · counts ${m.weightPercent}%"); Note(m.explanation.replace("<=", "up to").replace(">=", "at least"))
            com.example.ui.components.StitchProgressTrack(m.score / 100f, activeColor = scoreColor(m.score))
        }
        StitchHairline()
    }
    item { StitchSectionHeader("Look closer", Modifier.padding(top = 16.dp)); StitchHairline() }
    item { LinkRow("Debt & commitments", "Loans, cards and EMIs", "health_debt") { go("debt") } }
    item { LinkRow("Budgets", "Limits for this month", "health_budgets") { onPlanning("BUDGETS") } }
    item { LinkRow("Savings", "Savings rate and goals", "health_savings") { go("savings") } }
}

// Debt

@Composable
internal fun DebtPage(s: InsightsUiState, go: (String) -> Unit) {
    val fin = LocalFinancialColors.current
    PageList("debt_page") {
    val masked = s.prefs.hideBalances
    val d = s.intelligence?.debtSummary ?: return@PageList
    val total = d.totalLoanOutstandingPaise + d.totalCardOutstandingPaise
    item {
        FigureBand("Total tracked debt", MoneyFormatter.formatPaise(total, masked), tag = d.debtToIncomeBps?.let { "${percent1(it.toLong(), 10_000)} of income" }, tagColor = if ((d.debtToIncomeBps ?: 0) > 4000) fin.expense else fin.income, color = if (total > 0 && !masked) fin.credit else MaterialTheme.colorScheme.onSurface,
            figures = listOf(Triple("Loan principal", MoneyFormatter.formatPaise(d.totalLoanOutstandingPaise, masked), null), Triple("Card outstanding", MoneyFormatter.formatPaise(d.totalCardOutstandingPaise, masked), null)))
    }
    item { StitchSectionHeader("Commitments & ratios", Modifier.padding(top = 16.dp)); StitchHairline() }
    item { StitchKeyValue("Monthly EMIs", d.monthlyEmiTotalPaise, masked) }
    item { StitchKeyValue("Loan interest a month, estimated", d.estimatedMonthlyInterestBurdenPaise, masked) }
    if (d.totalCardLimitPaise > 0) {
        item { StitchKeyValue("Available credit of ${MoneyFormatter.formatPaise(d.totalCardLimitPaise, masked)}", (d.totalCardLimitPaise - d.totalCardOutstandingPaise).coerceAtLeast(0), masked, fin.income) }
        item { StitchKeyValue("Credit utilization", percent1(d.cardUtilizationBps.toLong(), 10_000), if (d.cardUtilizationBps > 3000) fin.warning else fin.income) }
    }
    val bills = s.cards.filter { !it.isArchived }.sumOf { AccountingEngine.computeCreditCardSummary(it, s.transactions).statementDuePaise }
    item { StitchKeyValue("Next card bills and EMIs", bills + d.monthlyEmiTotalPaise, masked, fin.warning) }
    s.intelligence.recurringCommittedMonthlyPaise.takeIf { it > 0 }?.let { item { StitchKeyValue("Recurring bills a month", it, masked) } }
    item { StitchSectionHeader("Look closer", Modifier.padding(top = 16.dp)); StitchHairline() }
    item { LinkRow("Credit utilization analysis", if (s.cards.none { !it.isArchived }) "No cards" else "${percent1(d.cardUtilizationBps.toLong(), 10_000)} of your limits used", "debt_cards") { go("utilization") } }
    items(s.loans.filter { it.isRunning() }) { l -> LinkRow("Repayment of ${l.name}", "${repaidPercent(listOf(l))}% repaid · Principal and interest", "debt_loan") { go("repayment:${l.id}") } }
    item { Note("The share of income compares monthly EMIs with your take-home salary, or this month's income without one. It is your own ratio, not a credit bureau's.", Modifier.padding(top = 12.dp)) }
    }
}

@Composable
internal fun UtilizationPage(s: InsightsUiState, onPlanning: (String) -> Unit) {
    val fin = LocalFinancialColors.current
    PageList("utilization_page") {
    val masked = s.prefs.hideBalances
    val cards = s.cards.filter { !it.isArchived }.map { it to AccountingEngine.computeCreditCardSummary(it, s.transactions) }
    if (cards.isEmpty()) { item { Lead("No credit cards", note = "Add a card in Planning to see how much of its limit is used.") }; item { MainButton("Open cards", "utilization_open") { onPlanning("CARDS") } }; return@PageList }
    val used = cards.sumOf { it.second.currentOutstandingPaise }; val limit = cards.sumOf { it.first.creditLimitPaise }
    item {
        FigureBand("Overall utilization", if (limit > 0) percent1(used, limit) else "No limit set", tag = if (limit <= 0) null else if (used * 100 <= limit * 30) "Under 30%" else "Above 30%", tagColor = if (used * 100 <= limit * 30) fin.income else fin.warning, bar = if (limit > 0) (used.toFloat() / limit).coerceIn(0f, 1f) else null,
            figures = listOf(Triple("Used", MoneyFormatter.formatPaise(used, masked), null), Triple("Total limit", MoneyFormatter.formatPaise(limit, masked), null)))
    }
    item { StitchSectionHeader("Tracked cards", Modifier.padding(top = 16.dp)); StitchHairline() }
    items(cards) { (c, x) -> LinkRow("${c.bankName} card ••${c.lastFourDigits}", (if (c.creditLimitPaise > 0) "${percent1(x.currentOutstandingPaise, c.creditLimitPaise)} · ${MoneyFormatter.formatPaise(x.currentOutstandingPaise, masked)} of ${MoneyFormatter.formatPaise(c.creditLimitPaise, masked)}" else "Limit not set") + if (x.currentOutstandingPaise > 0) " · Due ${DateUtils.formatDayMonth(x.nextDueDateMillis)}" else "", "utilization_card") { onPlanning("CARDS:${c.id}") } }
    item { Note("Card purchases count as spending when you buy. Paying the bill is a transfer. EMIs still to be billed are shown on each card's page.", Modifier.padding(top = 12.dp)) }
    }
}

@Composable
internal fun RepaymentPage(id: String, s: InsightsUiState, onPlanning: (String) -> Unit) = PageList("repayment_page") {
    val masked = s.prefs.hideBalances
    val l = s.loans.firstOrNull { it.id == id } ?: run { item { Note("This loan is no longer tracked.") }; return@PageList }
    val c = LoanEngine.interestComparison(l); val left = LoanEmiCalculator.effectiveOutstandingPaise(l); val paid = repaidPercent(listOf(l)); val months = (l.tenureMonths - l.paidInstallments).coerceAtLeast(0)
    item { FigureBand("Outstanding principal", MoneyFormatter.formatPaise(left, masked), tag = "$paid% repaid", bar = paid / 100f, figures = listOf(Triple("Interest left", MoneyFormatter.formatPaise(c.remainingInterestPaise, masked), null), Triple("EMIs still to pay", MoneyFormatter.formatPaise(l.emiAmountPaise * months, masked), null))) }
    item { StitchSectionHeader(l.name, Modifier.padding(top = 16.dp)); StitchHairline() }
    item { StitchKeyValue("Monthly EMI", l.emiAmountPaise, masked) }
    item { StitchKeyValue("Remaining tenure", "$months of ${l.tenureMonths} months") }
    item { StitchKeyValue("Interest rate", if (l.interestRateBps > 0) String.format(Locale.US, "%.2f%% a year", l.interestRateBps / 100.0) else "Not known") }
    item { StitchKeyValue("Interest paid so far", c.paidInterestToDatePaise, masked) }
    item { StitchKeyValue("Interest over the whole loan", c.estimatedTotalInterestPaise, masked) }
    item { Note("Only the principal part of an EMI lowers what you owe. Interest is worked out from the schedule.", Modifier.padding(top = 12.dp)); MainButton("View repayment schedule", "repayment_schedule") { onPlanning("LOANS:${l.id}:schedule") }; QuietButton("Open loan details", "repayment_loan") { onPlanning("LOANS:${l.id}") } }
}

// Exports kept from the older Insights page

@Composable
internal fun InsightsExportsPage(s: InsightsUiState, onReports: () -> Unit, monthlyPdf: () -> Unit, annualPdf: () -> Unit, csv: () -> Unit, json: () -> Unit, share: () -> Unit) = PageList("insights_exports_page") {
    item { StitchSectionHeader("Reports"); StitchHairline() }
    item { LinkRow("All reports", "Choose dates, accounts and categories. PDF or CSV", "insights_all_reports", onReports) }
    item { LinkRow("Monthly PDF statement", DateUtils.formatMonthLabel(s.selectedMonthKey), "export_month_pdf", monthlyPdf) }
    item { LinkRow("Annual PDF report", s.selectedMonthKey.take(4), "export_year_pdf", annualPdf) }
    item { StitchSectionHeader("Data", Modifier.padding(top = 16.dp)); StitchHairline() }
    item { LinkRow("Transactions as CSV", "Not encrypted", "export_csv", csv) }
    item { LinkRow("Everything as JSON", "Not encrypted", "export_json", json) }
    item { LinkRow("Share the monthly summary", "Only the savings rate, as text", "export_share", share) }
}
