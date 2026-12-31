package com.example.ui.screens.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AnalyticsEngine
import com.example.domain.engine.FinancialYear
import com.example.domain.engine.MonthlyCashFlowSummary
import com.example.domain.engine.SpendingEngine
import com.example.domain.engine.SpendingEntry
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchFigure
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchMonthArrows
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.components.largeText
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note
import com.example.ui.screens.salary.PageList
import com.example.ui.theme.LocalFinancialColors
import java.util.Locale

internal fun shortMonth(key: String) = DateUtils.formatShortMonth(key).substringBefore(' ')
internal fun monthOnly(key: String) = DateUtils.formatMonthLabel(key).substringBefore(' ')
internal fun signed(paise: Long, masked: Boolean) = if (masked) "₹ •••••" else (if (paise > 0) "+" else "") + MoneyFormatter.formatPaise(paise)
internal fun percent1(part: Long, whole: Long): String = if (whole <= 0) "0%" else String.format(Locale.US, "%.1f%%", part * 100.0 / whole)
/** "+9.1% vs Nov", or null without anything to compare with. */
internal fun versus(now: Long, before: Long, beforeKey: String): String? =
    if (before == 0L) null else if (now == before) "same as ${shortMonth(beforeKey)}" else String.format(Locale.US, "%+.1f%% vs %s", (now - before) * 100.0 / kotlin.math.abs(before), shortMonth(beforeKey))

/** The month a page is about, with arrows, and optional range tabs. */
@Composable
internal fun MonthLine(label: String, onShift: (Int) -> Unit, tabs: List<String> = emptyList(), selected: Int = 0, onSelect: (Int) -> Unit = {}) = Column(Modifier.padding(bottom = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        StitchMonthArrows(onPrev = { onShift(-1) }, onNext = { onShift(1) })
    }
    if (tabs.isNotEmpty()) StitchUnderlineTabs(tabs.map { StitchTab(it, "range_$it") }, selected, onSelect)
}

/** The large figure of a page. [tag] sits beside it, or below with large text. */
@Composable
internal fun FigureBand(label: String, value: String, tag: String? = null, tagColor: Color = LocalFinancialColors.current.income, color: Color = MaterialTheme.colorScheme.onSurface, note: String? = null, figures: List<Triple<String, String, Color?>> = emptyList(), bar: Float? = null) =
    StitchTonalBand {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val beside = !largeText() && value.length + (tag?.length ?: 0) < 30
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, style = StitchTextStyles.displayMobile, color = color, modifier = Modifier.weight(1f).testTag("page_figure"))
                if (tag != null && beside) StitchTag(tag, tagColor)
            }
            if (tag != null && !beside) StitchTag(tag, tagColor)
            bar?.let { com.example.ui.components.StitchProgressTrack(it, Modifier.padding(vertical = 4.dp)) }
            note?.let { Note(it) }
            if (figures.isNotEmpty()) {
                StitchHairline(Modifier.padding(top = 4.dp))
                figures.chunked(if (largeText()) 1 else if (figures.size > 2 && figures.any { it.second.length > 10 }) 2 else 3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (l, v, c) ->
                            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(l, style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(v, style = StitchTextStyles.titleMd, color = c ?: MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }

/** Bars around a zero line, the last or [strong] one dark, losses red. One description is read instead of every bar. */
@Composable
internal fun BarBand(values: List<Long>, labels: List<String>, masked: Boolean, what: String, strong: Int = values.lastIndex, note: String? = null) {
    if (values.isEmpty()) return
    val fin = LocalFinancialColors.current
    val colors = MaterialTheme.colorScheme
    val said = if (masked) "$what chart, amounts hidden" else "$what: " + values.indices.filter { values.size <= 12 || values[it] != 0L }.joinToString { "${labels[it]} ${MoneyFormatter.formatPaise(values[it])}" }
    StitchTonalBand {
        Column(Modifier.padding(16.dp).semantics(mergeDescendants = true) { contentDescription = said }) {
            Canvas(Modifier.fillMaxWidth().height(96.dp)) {
                val top = values.max().coerceAtLeast(0).toFloat(); val low = values.min().coerceAtMost(0).toFloat()
                val span = (top - low).takeIf { it > 0 } ?: 1f
                val zero = size.height * (if (masked) 1f else top / span)
                val slot = size.width / values.size; val wide = minOf(slot * 0.62f, 36.dp.toPx())
                values.forEachIndexed { i, v ->
                    // Hidden balances: equal bars, since heights would give the amounts away.
                    val h = if (masked) size.height * 0.5f else (kotlin.math.abs(v) / span * size.height).coerceAtLeast(if (v == 0L) 0f else 3.dp.toPx())
                    val color = when { !masked && v < 0 -> fin.expense; i == strong -> colors.primary; else -> colors.surfaceContainerHighest }
                    drawRoundRect(color, Offset(slot * i + (slot - wide) / 2, if (masked || v >= 0) zero - h else zero), Size(wide, h), CornerRadius(4.dp.toPx()))
                }
                drawLine(colors.outlineVariant, Offset(0f, zero), Offset(size.width, zero), 1.dp.toPx())
            }
            // A label for each of 31 days wouldn't fit, so the days show every fifth.
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
                labels.forEachIndexed { i, l ->
                    if (labels.size <= 12) Text(l, style = StitchTextStyles.monoSm, color = if (!masked && values[i] < 0) fin.expense else if (i == strong) colors.onSurface else colors.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
                    else if (i % 5 == 0) Text(l, style = StitchTextStyles.monoSm, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            note?.let { Note(it, Modifier.padding(top = 8.dp)) }
        }
    }
}

/** Shares of a whole in one line. The rows below name each part, so the bar itself is silent. */
@Composable
internal fun ShareBar(parts: List<Pair<Long, Color>>, masked: Boolean) = Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    val all = parts.filter { it.first > 0 }
    all.forEach { (p, c) -> Box(Modifier.weight(if (masked) 1f else (p.toFloat() / all.sumOf { it.first }).coerceAtLeast(0.01f)).height(8.dp).background(c)) }
}

/** Five steps of the theme, for parts without a colour of their own. */
@Composable
internal fun partColors(): List<Color> = listOf(MaterialTheme.colorScheme.primary, LocalFinancialColors.current.credit, MaterialTheme.colorScheme.tertiary, LocalFinancialColors.current.warning, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.outline)

@Composable
internal fun SumHeader(title: String, paise: Long, masked: Boolean, color: Color = MaterialTheme.colorScheme.onSurface) = Column(Modifier.padding(top = 20.dp)) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = StitchTextStyles.headlineMd, modifier = Modifier.weight(1f).semantics { heading() })
        StitchAmount(paise, masked, color = color)
    }
    StitchHairline()
}

// Cash flow

@Composable
internal fun CashFlowPage(s: InsightsUiState, onShift: (Int) -> Unit, go: (String) -> Unit, onIncome: () -> Unit, onPlanned: () -> Unit) {
    var range by rememberSaveable { mutableIntStateOf(0) }
    val masked = s.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val months = when (range) { 0 -> s.monthlyTrend.takeLast(1); 1 -> s.monthlyTrend.takeLast(3); else -> s.financialYearTrend }
    val net = months.sumOf { it.savingsPaise }; val income = months.sumOf { it.incomePaise }; val spent = months.sumOf { it.expensePaise }
    val key = s.selectedMonthKey
    PageList("cash_flow_page") {
        item { MonthLine("${DateUtils.formatMonthLabel(key)} · Recorded entries", onShift, listOf("1M", "3M", "FY"), range) { range = it } }
        item {
            val before = s.monthlyTrend.getOrNull(s.monthlyTrend.size - 2)
            FigureBand(listOf("Net cash flow", "Net, last 3 months", "Net, FY ${financialYearLabel(key)} so far")[range], signed(net, masked), color = if (masked) MaterialTheme.colorScheme.onSurfaceVariant else if (net < 0) fin.expense else fin.income,
                tag = if (range == 0 && !masked && before != null) versus(net, before.savingsPaise, before.monthKey) else null, tagColor = if (before != null && net < before.savingsPaise) fin.expense else fin.income,
                figures = listOf(Triple("Total income", MoneyFormatter.formatPaise(income, masked), fin.income), Triple("Total expenses", MoneyFormatter.formatPaise(spent, masked), null)))
        }
        item { StitchSectionHeader("Monthly surplus", Modifier.padding(top = 16.dp), "${shortMonth(key)} ledger") { go("month:$key") } }
        item {
            val worst = s.monthlyTrend.filter { it.savingsPaise < 0 }.minByOrNull { it.savingsPaise }
            BarBand(s.monthlyTrend.map { it.savingsPaise }, s.monthlyTrend.map { shortMonth(it.monthKey) }, masked, "Surplus by month",
                note = worst?.takeIf { !masked }?.let { "In ${monthOnly(it.monthKey)} you spent ${MoneyFormatter.formatPaise(-it.savingsPaise)} more than you earned." })
        }
        item { StitchSectionHeader("Recorded and planned", Modifier.padding(top = 16.dp)); StitchHairline() }
        item { LinkRow("Income analysis", "${MoneyFormatter.formatPaise(income, masked)} recorded · Sources and history", "cash_income", onIncome) }
        item { LinkRow("Expense analysis", "${MoneyFormatter.formatPaise(spent, masked)} recorded · Transfers left out", "cash_expense") { go("spending") } }
        s.forecast.firstOrNull()?.let { f ->
            item {
                StitchListRow("Planned bills and EMIs, ${f.monthLabel.substringBefore(' ')}", supporting = "Not paid yet, so not in the figures above", onClick = onPlanned, showBottomDivider = true, trailing = { Text(MoneyFormatter.formatPaise(f.committedEmisAndBillsPaise, masked), style = StitchTextStyles.titleMd, color = fin.warning) })
            }
            item { StitchSectionHeader("Next three months, estimated", Modifier.padding(top = 16.dp)); StitchHairline() }
            items(s.forecast) { StitchListRow(it.monthLabel, supporting = "From your salary or average income, usual spending, bills and EMIs", showBottomDivider = true, trailing = { Text(signed(it.projectedNetCashFlowPaise, masked), style = StitchTextStyles.titleMd) }) }
        }
        item { StitchSectionHeader("More", Modifier.padding(top = 16.dp)); StitchHairline() }
        item { LinkRow("Cash flow history", "Month by month, this financial year", "cash_history") { go("cashHistory") } }
        s.yearInReview?.let { y -> item { LinkRow("Year in review, ${y.year}", "Peaks, best month, top category", "cash_year") { go("year") } } }
    }
}

@Composable
internal fun CashFlowMonthPage(key: String, s: InsightsUiState, onOpenCategory: (String) -> Unit) = PageList("cash_month_page") {
    val masked = s.prefs.hideBalances
    val flow = AccountingEngine.computeMonthlyCashFlow(key, s.transactions)
    val (start, end) = DateUtils.monthBounds(key)
    val live = s.transactions.filter { !it.isDeleted && it.status == "CONFIRMED" && it.timestampMillis in start..end }
    val names = s.accountSummaries.associate { it.account.id to it.account.name }
    val credits = live.filter { it.type == "INCOME" && it.categoryId !in AccountingEngine.TRANSFER_ONLY_CATEGORIES }.sortedByDescending { it.amountPaise }
    val parts = AnalyticsEngine.categoryBreakdown(key, s.transactions, s.categories, s.splits)
    val left = live.filter { it.type == "TRANSFER" || it.categoryId in AccountingEngine.TRANSFER_ONLY_CATEGORIES }.sumOf { it.amountPaise }
    item { SumHeader("Money in", flow.incomePaise, masked, LocalFinancialColors.current.income) }
    if (credits.isEmpty()) item { Note("No income recorded in ${DateUtils.formatMonthLabel(key)}.", Modifier.padding(vertical = 12.dp)) }
    items(credits, key = { it.id }) { StitchListRow(it.merchant.ifBlank { "Income" }, supporting = listOfNotNull(DateUtils.formatDayMonth(it.timestampMillis), names[it.accountId]).joinToString(" · "), showBottomDivider = true, trailing = { StitchAmount(it.amountPaise, masked, showPlusForPositive = true) }) }
    item { SumHeader("Money out", flow.expensePaise, masked, LocalFinancialColors.current.expense) }
    if (parts.isEmpty()) item { Note("No spending recorded in ${DateUtils.formatMonthLabel(key)}.", Modifier.padding(vertical = 12.dp)) }
    items(parts) { c -> StitchListRow(c.categoryName, onClick = { onOpenCategory(c.categoryId.orEmpty()) }, titleStyle = StitchTextStyles.bodyLg, showBottomDivider = true, trailing = { StitchAmount(c.amountPaise, masked) }) }
    unplacedRefund(parts.sumOf { it.amountPaise }, flow)?.let { item { StitchListRow("Refunds without a purchase", supporting = "They lower the total, but no category here", showBottomDivider = true, trailing = { StitchAmount(-it, masked) }) } }
    if (left > 0) item {
        StitchTonalBand(Modifier.padding(top = 20.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row { Text("Left out of both", style = StitchTextStyles.titleMd, modifier = Modifier.weight(1f)); StitchAmount(left, masked) }
                Note("Moves between your accounts, card bill payments, and money lent, borrowed or settled. Counting them would count money twice.")
            }
        }
    }
}

/** A refund of something bought in another month lowers the month's total without lowering any of its categories. */
internal fun unplacedRefund(categories: Long, flow: MonthlyCashFlowSummary): Long? = (categories - flow.expensePaise).takeIf { it > 0 }

@Composable
internal fun CashFlowHistoryPage(s: InsightsUiState, go: (String) -> Unit) {
    val fin = LocalFinancialColors.current
    PageList("cash_history_page") {
    val masked = s.prefs.hideBalances
    val months = s.financialYearTrend.filter { it.incomePaise != 0L || it.expensePaise != 0L }.reversed()
    val net = months.sumOf { it.savingsPaise }
    item {
        FigureBand("FY ${financialYearLabel(s.selectedMonthKey)}, April to ${monthOnly(s.selectedMonthKey)}", signed(net, masked), color = if (masked) MaterialTheme.colorScheme.onSurfaceVariant else if (net < 0) fin.expense else fin.income,
            tag = if (months.isEmpty()) null else "${months.count { it.savingsPaise > 0 }} of ${months.size} positive", note = "In ${MoneyFormatter.formatPaise(months.sumOf { it.incomePaise }, masked)}, out ${MoneyFormatter.formatPaise(months.sumOf { it.expensePaise }, masked)}. Transfers left out.")
    }
    item { StitchSectionHeader("Monthly ledger", Modifier.padding(top = 16.dp)); StitchHairline() }
    if (months.isEmpty()) item { Note("Nothing recorded this financial year yet.", Modifier.padding(vertical = 12.dp)) }
    items(months, key = { it.monthKey }) { m ->
        StitchListRow(DateUtils.formatMonthLabel(m.monthKey), supporting = "In ${MoneyFormatter.formatPaise(m.incomePaise, masked)} · Out ${MoneyFormatter.formatPaise(m.expensePaise, masked)}", onClick = { go("month:${m.monthKey}") }, showBottomDivider = true, modifier = Modifier.testTag("month_row"),
            trailing = { StitchAmount(m.savingsPaise, masked, showPlusForPositive = true) })
    }
    }
}

@Composable
internal fun YearPage(s: InsightsUiState) = PageList("year_page") {
    val y = s.yearInReview ?: return@PageList
    val masked = s.prefs.hideBalances
    item { FigureBand("Saved in ${y.year}, January to December", signed(y.totalSavingsPaise, masked), tag = "${y.savingsRatePercent}% of income", figures = listOf(Triple("Income", MoneyFormatter.formatPaise(y.totalIncomePaise, masked), LocalFinancialColors.current.income), Triple("Spending", MoneyFormatter.formatPaise(y.totalExpensePaise, masked), null))) }
    item { StitchSectionHeader("Highlights", Modifier.padding(top = 16.dp)); StitchHairline() }
    item { StitchKeyValue("Highest spending", "${y.highestSpendMonthLabel}, ${MoneyFormatter.formatPaise(y.highestSpendMonthPaise, masked)}") }
    item { StitchKeyValue("Best month for saving", "${y.bestSavingsMonthLabel}, ${MoneyFormatter.formatPaise(y.bestSavingsMonthPaise, masked)}") }
    y.topCategories.firstOrNull()?.let { item { StitchKeyValue("Top category", "${it.categoryName}, ${it.sharePercent}%") } }
    y.topMerchants.firstOrNull()?.let { item { StitchKeyValue("Top payee", "${it.merchant}, ${MoneyFormatter.formatPaise(it.totalPaise, masked)}") } }
    item { StitchKeyValue("Goals completed", "${y.goalsCompletedCount}") }
    item { StitchKeyValue("Entries", "${y.totalTransactions}") }
}

// Spending

@Composable
internal fun SpendingPage(s: InsightsUiState, onShift: (Int) -> Unit, go: (String) -> Unit) {
    var view by rememberSaveable { mutableIntStateOf(1) }
    val masked = s.prefs.hideBalances
    val key = s.selectedMonthKey; val before = s.monthlyTrend.getOrNull(s.monthlyTrend.size - 2)
    val flow = s.monthlyTrend.lastOrNull() ?: AccountingEngine.computeMonthlyCashFlow(key, s.transactions)
    val entries = remember(s.transactions, key) { SpendingEngine.entries(key, s.transactions) }
    val recurring = entries.filter { it.recurring }.sumOf { it.paise }
    // The current month is averaged over the days so far; days that haven't come yet would make it look low.
    val days = if (key == DateUtils.currentMonthKey()) DateUtils.dayOfMonth(System.currentTimeMillis()) else DateUtils.daysInMonth(key)
    PageList("spending_page") {
        item { MonthLine("${DateUtils.formatMonthLabel(key)} · $days days", onShift, listOf("Daily", "Weekly", "Monthly"), view) { view = it } }
        item {
            FigureBand("${monthOnly(key)} spending", MoneyFormatter.formatPaise(flow.expensePaise, masked), tag = if (masked || before == null) null else versus(flow.expensePaise, before.expensePaise, before.monthKey),
                tagColor = if (before != null && flow.expensePaise > before.expensePaise) LocalFinancialColors.current.expense else LocalFinancialColors.current.income,
                figures = listOf(Triple("Average a day", MoneyFormatter.formatPaise(flow.expensePaise / days / 100 * 100, masked), null), Triple("Recurring", MoneyFormatter.formatPaise(recurring, masked), null), Triple(if (entries.sumOf { it.paise } > flow.expensePaise) "Everything else, less refunds" else "Everything else", MoneyFormatter.formatPaise(flow.expensePaise - recurring, masked), null)))
        }
        item { StitchSectionHeader(listOf("Day by day", "Weekly rhythm", "Last six months")[view], Modifier.padding(top = 16.dp)) }
        item {
            when (view) {
                0 -> BarBand(s.dailySeries.map { it.second }, s.dailySeries.map { "${it.first}" }, masked, "Spending by day", strong = s.dailySeries.indices.maxByOrNull { s.dailySeries[it].second } ?: -1)
                1 -> SpendingEngine.weekly(s.dailySeries).let { w -> BarBand(w, w.indices.map { "W${it + 1}" }, masked, "Spending by week", strong = w.indices.maxByOrNull { w[it] } ?: -1, note = "Weeks count from the 1st. The coloured bar is the highest.") }
                else -> BarBand(s.monthlyTrend.map { it.expensePaise }, s.monthlyTrend.map { shortMonth(it.monthKey) }, masked, "Spending by month")
            }
        }
        item { StitchSectionHeader("Explore spending", Modifier.padding(top = 16.dp)); StitchHairline() }
        item { LinkRow("Category breakdown", "${s.categoryBreakdown.size} categories", "spending_categories") { go("categories") } }
        item { LinkRow("Merchant analysis", "Top payees, how often and how much", "spending_merchants") { go("merchants") } }
        item { LinkRow("Top & unusual expenses", s.intelligence?.unusualSpendingAlerts.orEmpty().let { if (it.isEmpty()) "Largest entries" else "${it.size} above the usual level" }, "spending_unusual") { go("unusual") } }
        if (s.paymentBreakdown.isNotEmpty()) {
            item { StitchSectionHeader("How you paid", Modifier.padding(top = 16.dp)); StitchHairline() }
            items(s.paymentBreakdown) { p -> StitchListRow(p.method.label, supporting = "${p.count} ${if (p.count == 1) "entry" else "entries"}", showBottomDivider = true, trailing = { StitchAmount(p.amountPaise, masked) }) }
            if (entries.sumOf { it.paise } > flow.expensePaise) item { Note("Refunds of ${MoneyFormatter.formatPaise(entries.sumOf { it.paise } - flow.expensePaise, masked)} are taken off the total above, not off single entries.", Modifier.padding(top = 8.dp)) }
        }
    }
}

@Composable
internal fun CategoriesPage(s: InsightsUiState, onShift: (Int) -> Unit, go: (String) -> Unit) = PageList("categories_page") {
    val masked = s.prefs.hideBalances
    val key = s.selectedMonthKey; val before = DateUtils.shiftMonthKey(key, -1)
    val old = AnalyticsEngine.categoryBreakdown(before, s.transactions, s.categories, s.splits).associate { it.categoryId to it.amountPaise }
    val total = s.categoryBreakdown.sumOf { it.amountPaise }
    item { MonthLine(DateUtils.formatMonthLabel(key), onShift) }
    item {
        Row(Modifier.padding(bottom = 8.dp)) { Text("In categories", style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)); StitchAmount(total, masked) }
        ShareBar(s.categoryBreakdown.map { it.amountPaise to Color(it.colorHex) }, masked)
    }
    item { StitchSectionHeader("Compared with ${monthOnly(before)}", Modifier.padding(top = 16.dp)); StitchHairline() }
    if (s.categoryBreakdown.isEmpty()) item { Note("No spending recorded in ${DateUtils.formatMonthLabel(key)}.", Modifier.padding(vertical = 12.dp)) }
    items(s.categoryBreakdown) { c ->
        val change = if (masked) null else versus(c.amountPaise, old[c.categoryId] ?: 0, before) ?: "not in ${shortMonth(before)}"
        StitchListRow(c.categoryName, supporting = listOfNotNull(percent1(c.amountPaise, total), change).joinToString(" · "), onClick = { go("category:${c.categoryId.orEmpty()}") }, showBottomDivider = true, modifier = Modifier.testTag("category_row"),
            leading = { com.example.ui.components.StitchDot(Color(c.colorHex)) }, trailing = { StitchAmount(c.amountPaise, masked) })
    }
    s.monthlyTrend.lastOrNull()?.let { flow -> unplacedRefund(total, flow)?.let { item { StitchListRow("Refunds without a purchase this month", showBottomDivider = true, trailing = { StitchAmount(-it, masked) }) } } }
}

@Composable
private fun EntryRow(e: SpendingEntry, masked: Boolean, detail: String?, color: Color = MaterialTheme.colorScheme.onSurface) = StitchListRow(
    e.tx.merchant.ifBlank { "Expense" }, supporting = listOfNotNull(DateUtils.formatDayMonth(e.tx.timestampMillis), "Recurring".takeIf { e.recurring }, detail, "Part of ${MoneyFormatter.formatPaise(e.tx.amountPaise, masked)}".takeIf { e.paise != e.tx.amountPaise }).joinToString(" · "),
    showBottomDivider = true, trailing = { StitchAmount(e.paise, masked, color = color) }
)

@Composable
internal fun CategoryPage(id: String?, key: String, s: InsightsUiState, onBudget: (String?) -> Unit) = PageList("category_page") {
    val masked = s.prefs.hideBalances; val before = DateUtils.shiftMonthKey(key, -1)
    fun of(k: String) = AnalyticsEngine.categoryBreakdown(k, s.transactions, s.categories, s.splits).firstOrNull { it.categoryId == id }?.amountPaise ?: 0L
    val now = of(key); val old = of(before)
    // Months without any spending at all are gaps in the records, not months of zero.
    val past = (1..3).map { DateUtils.shiftMonthKey(key, -it) }.filter { AccountingEngine.computeMonthlyCashFlow(it, s.transactions).expensePaise > 0 }
    val entries = SpendingEngine.inCategory(SpendingEngine.entries(key, s.transactions), id, s.splits)
    item {
        FigureBand(DateUtils.formatMonthLabel(key), MoneyFormatter.formatPaise(now, masked), tag = if (masked) null else versus(now, old, before), tagColor = if (now > old) LocalFinancialColors.current.expense else LocalFinancialColors.current.income,
            figures = listOf(Triple("Share", percent1(now, AnalyticsEngine.categoryBreakdown(key, s.transactions, s.categories, s.splits).sumOf { it.amountPaise }), null), Triple("${past.size}-month average", if (past.isEmpty()) "No history" else MoneyFormatter.formatPaise(past.sumOf(::of) / past.size, masked), null), Triple("Entries", "${entries.size}", null)))
    }
    item { StitchSectionHeader("Top payees", Modifier.padding(top = 16.dp)); StitchHairline() }
    items(SpendingEngine.byPayee(entries).take(5)) { PayeeRow(it, masked) }
    item { StitchSectionHeader("Entries", Modifier.padding(top = 16.dp)); StitchHairline() }
    if (entries.isEmpty()) item { Note("No entries in ${DateUtils.formatMonthLabel(key)}.", Modifier.padding(vertical = 12.dp)) }
    items(entries, key = { it.tx.id }) { EntryRow(it, masked, null) }
    if (entries.sumOf { it.paise } > now) item { Note("Refunds of ${MoneyFormatter.formatPaise(entries.sumOf { it.paise } - now, masked)} are taken off the total.", Modifier.padding(top = 8.dp)) }
    val budget = s.budgets.firstOrNull { !it.isDeleted && it.monthKey == key && it.categoryId == id }
    item { StitchPillButton(if (budget != null) "Open category budget" else "Open budgets", { onBudget(budget?.id) }, Modifier.fillMaxWidth().padding(top = 20.dp).testTag("category_budget")) }
}

@Composable
private fun PayeeRow(p: com.example.domain.engine.PayeeSpending, masked: Boolean) = StitchListRow(
    p.payee, supporting = listOfNotNull("${p.count} ${if (p.count == 1) "payment" else "payments"}", "average ${MoneyFormatter.formatPaise(p.averagePaise, masked)}".takeIf { p.count > 1 }, "Recurring".takeIf { p.recurring }).joinToString(" · "),
    showBottomDivider = true, modifier = Modifier.testTag("payee_row"), trailing = { StitchAmount(p.paise, masked) }
)

@Composable
internal fun MerchantsPage(s: InsightsUiState, onShift: (Int) -> Unit) = PageList("merchants_page") {
    val masked = s.prefs.hideBalances; val key = s.selectedMonthKey
    val entries = SpendingEngine.entries(key, s.transactions); val all = SpendingEngine.byPayee(entries); val top = all.take(5)
    item { MonthLine(DateUtils.formatMonthLabel(key), onShift) }
    item { FigureBand("Top ${top.size} payees", MoneyFormatter.formatPaise(top.sumOf { it.paise }, masked), note = if (all.isEmpty()) "No spending recorded this month." else "${percent1(top.sumOf { it.paise }, entries.sumOf { it.paise })} of what you spent, before refunds, in ${top.sumOf { it.count }} of ${entries.size} payments.") }
    item { StitchSectionHeader("By total spend", Modifier.padding(top = 16.dp)); StitchHairline() }
    items(all.take(50)) { PayeeRow(it, masked) }
    if (all.size > 50) item { Note("${all.size - 50} more payees with smaller amounts.", Modifier.padding(top = 8.dp)) }
}

@Composable
internal fun UnusualPage(s: InsightsUiState, onShift: (Int) -> Unit) {
    val fin = LocalFinancialColors.current
    PageList("unusual_page") {
    val masked = s.prefs.hideBalances; val key = s.selectedMonthKey
    val alerts = s.intelligence?.unusualSpendingAlerts.orEmpty(); val names = s.categories.associate { it.id to it.name }
    item { MonthLine(DateUtils.formatMonthLabel(key), onShift) }
    if (alerts.isEmpty()) item { com.example.ui.screens.data.Lead("Nothing unusual", note = s.intelligence?.dataQualityNotes?.firstOrNull { it.startsWith("Insufficient") } ?: "Nothing is at least 1.5 times its recent average and ₹1,000 above it.") }
    items(alerts) { a ->
        com.example.ui.screens.data.Lead("Above the recent average", if (masked) "${a.label} is higher than usual" else "${a.label} reached ${MoneyFormatter.formatPaise(a.currentPaise)}", if (masked) "${a.multiplierPercent}% of its average." else "The average is ${MoneyFormatter.formatPaise(a.baselineAvgPaise)}, so this is ${MoneyFormatter.formatPaise(a.excessPaise)} more.", fin.warning, Modifier.padding(bottom = 12.dp))
    }
    item { StitchSectionHeader("Largest expenses", Modifier.padding(top = 16.dp)); StitchHairline() }
    val high = alerts.map { it.label }.toSet()
    val entries = SpendingEngine.entries(key, s.transactions).take(10)
    if (entries.isEmpty()) item { Note("No spending recorded this month.", Modifier.padding(vertical = 12.dp)) }
    items(entries, key = { it.tx.id }) { EntryRow(it, masked, names[it.tx.categoryId], if (!it.recurring && (names[it.tx.categoryId] in high || it.tx.merchant in high)) fin.warning else MaterialTheme.colorScheme.onSurface) }
    }
}

// Savings

@Composable
internal fun SavingsPage(s: InsightsUiState, onShift: (Int) -> Unit, onGoals: (String?) -> Unit) {
    val fin = LocalFinancialColors.current
    PageList("savings_page") {
    val masked = s.prefs.hideBalances; val key = s.selectedMonthKey
    val m = s.monthlyTrend.lastOrNull(); val rate = m?.let { savingsRate(listOf(it)) }
    fun text(r: Double?) = if (r == null) "no income" else String.format(Locale.US, "%.1f%%", r)
    item { MonthLine(DateUtils.formatMonthLabel(key), onShift) }
    item {
        FigureBand("${monthOnly(key)} savings rate", if (masked) "•••" else if (rate == null) "No income" else text(rate), tag = m?.let { signed(it.savingsPaise, masked) }, tagColor = if ((m?.savingsPaise ?: 0) < 0) fin.expense else fin.income, color = if (rate == null || masked) MaterialTheme.colorScheme.onSurfaceVariant else if (rate < 0) fin.expense else fin.income,
            note = "Income ${MoneyFormatter.formatPaise(m?.incomePaise ?: 0, masked)} less spending ${MoneyFormatter.formatPaise(m?.expensePaise ?: 0, masked)}, as a share of income. Transfers between your accounts are left out.")
    }
    item { StitchSectionHeader("Goal progress", Modifier.padding(top = 16.dp), "All goals") { onGoals(null) }; StitchHairline() }
    val goals = s.goals.filter { !it.isDeleted && !it.isCompleted && it.targetAmountPaise > 0 }
    if (goals.isEmpty()) item { Note("No open goals.", Modifier.padding(vertical = 12.dp)) }
    items(goals) { g -> GoalLine(g.name, g.savedAmountPaise, g.targetAmountPaise, masked) }
    if (goals.size > 1) item { GoalLine("Together (${goals.size})", goals.sumOf { it.savedAmountPaise }, goals.sumOf { it.targetAmountPaise }, masked) }
    if (goals.isNotEmpty()) item { Note("Goals mark part of the money already in your accounts. They are not added to net worth.", Modifier.padding(top = 8.dp)) }
    item { StitchSectionHeader("Monthly savings", Modifier.padding(top = 16.dp)); StitchHairline() }
    items(s.monthlyTrend.filter { it.incomePaise != 0L || it.expensePaise != 0L }.reversed()) { StitchKeyValue(DateUtils.formatMonthLabel(it.monthKey) + if (masked) "" else " (${text(savingsRate(listOf(it)))})", signed(it.savingsPaise, masked), if (it.savingsPaise < 0) fin.expense else fin.income) }
    item { val fy = s.financialYearTrend; StitchKeyValue("FY ${financialYearLabel(key)} so far" + if (masked) "" else " (${text(savingsRate(fy))})", signed(fy.sumOf { it.savingsPaise }, masked)) }
    }
}

@Composable
private fun GoalLine(name: String, saved: Long, target: Long, masked: Boolean) = Column(Modifier.semantics(mergeDescendants = true) {}) {
    Row(Modifier.padding(top = 12.dp, bottom = 8.dp)) { Text(name, style = StitchTextStyles.titleMd, modifier = Modifier.weight(1f)); Text(if (masked) percent1(saved, target) else "${percent1(saved, target)} · ${MoneyFormatter.formatPaise(saved)}", style = StitchTextStyles.labelLg) }
    com.example.ui.components.StitchProgressTrack((saved.toFloat() / target).coerceIn(0f, 1f), Modifier.padding(bottom = 12.dp)); StitchHairline()
}
