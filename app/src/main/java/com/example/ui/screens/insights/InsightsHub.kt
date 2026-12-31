package com.example.ui.screens.insights

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.MonthlyCashFlowSummary
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchCashFlowLines
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchDot
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchMonthArrows
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.theme.LocalFinancialColors
import java.util.Locale

private val TITLES = mapOf(
    "cash" to "Cash flow", "cashHistory" to "Cash flow history", "year" to "Year in review", "spending" to "Spending", "categories" to "Categories", "merchants" to "Merchants", "unusual" to "Top & unusual",
    "savings" to "Savings analytics", "worth" to "Net worth", "worthHistory" to "Net worth history", "assets" to "Assets & liabilities", "interest" to "Savings interest", "health" to "Financial health",
    "healthDetails" to "Health breakdown", "debt" to "Debt & commitments", "utilization" to "Credit utilization", "repayment" to "Loan repayment", "exports" to "Reports & exports", "tax" to "Tax planner",
    "career" to "Income & savings", "opportunities" to "Opportunities"
)

/** Pages are "name" or "name:id". */
internal fun insightsTitle(page: String, state: InsightsUiState): String = page.substringAfter(':', "").let { arg ->
    when (page.substringBefore(':')) {
        "month" -> "${DateUtils.formatMonthLabel(arg).substringBefore(' ')} cash flow"
        "category" -> state.categories.firstOrNull { it.id == arg.substringBefore('@') }?.name ?: "Uncategorized"
        "holding" -> "Holdings detail"
        else -> TITLES[page.substringBefore(':')] ?: "Insights"
    }
}

/** Savings as a share of income over [months]; null without income. Negative when more was spent than earned. */
internal fun savingsRate(months: List<MonthlyCashFlowSummary>): Double? {
    val income = months.sumOf { it.incomePaise }
    return if (income <= 0L) null else months.sumOf { it.savingsPaise } * 100.0 / income
}

/** "2026–27" for any month from April 2026 to March 2027. */
internal fun financialYearLabel(monthKey: String): String {
    val year = monthKey.take(4).toInt()
    val start = if (monthKey.takeLast(2).toInt() >= 4) year else year - 1
    return "$start–${((start + 1) % 100).toString().padStart(2, '0')}"
}

/** Months from April up to and including [monthKey]: 1 for April, 12 for March. */
internal fun monthsIntoFinancialYear(monthKey: String): Int = (monthKey.takeLast(2).toInt() + 8) % 12 + 1

/** Insights landing page (Stitch `insights_openfinance`): the summary, then one row per deeper report. */
@Composable
internal fun InsightsHub(
    state: InsightsUiState,
    onShiftMonth: (Int) -> Unit,
    onOpen: (String) -> Unit,
    onOpenSalary: () -> Unit
) {
    var range by rememberSaveable { mutableIntStateOf(0) }
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val monthName = DateUtils.formatMonthLabel(state.selectedMonthKey).substringBefore(' ')
    val fy = financialYearLabel(state.selectedMonthKey)
    val months = when (range) {
        0 -> state.monthlyTrend.takeLast(1)
        1 -> state.monthlyTrend.takeLast(3)
        else -> state.financialYearTrend
    }
    val period = listOf(monthName, "the last 3 months", "FY $fy so far")[range]
    val rate = savingsRate(months)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("insights_hub"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${DateUtils.formatMonthLabel(state.selectedMonthKey)} · Local vault",
                        style = StitchTextStyles.bodySm,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    StitchMonthArrows(onPrev = { onShiftMonth(-1) }, onNext = { onShiftMonth(1) })
                }
                Text(
                    text = when {
                        masked -> "Savings are hidden."
                        rate == null -> "No income recorded in $period."
                        rate >= 0 -> "You saved ${percent(rate)} of ${if (range == 0) "$monthName income" else "income in $period"}."
                        else -> "You spent ${percent(-rate)} more than you earned in $period."
                    },
                    style = StitchTextStyles.headlineLg,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .semantics { heading() }
                )
                StitchUnderlineTabs(
                    tabs = listOf(StitchTab("1M"), StitchTab("3M"), StitchTab("FY")),
                    selectedIndex = range,
                    onSelect = { range = it }
                )
            }
        }

        item {
            val nw = state.netWorthBreakdown
            StitchTonalBand(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { onOpen("worth") }
            ) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Total net worth", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StitchAmount(nw.netWorthPaise, masked, style = StitchTextStyles.displayMobile)
                    val history = state.netWorthHistory
                    if (history.size >= 2 && !masked) {
                        val change = history.last().netWorthPaise - history[history.size - 2].netWorthPaise
                        Text(
                            "${if (change >= 0L) "+" else ""}${MoneyFormatter.formatPaise(change)} vs last month",
                            style = StitchTextStyles.labelMd,
                            color = if (change >= 0L) fin.income else fin.expense
                        )
                    }
                    StitchHairline()
                    Row {
                        Figure("Total assets", nw.totalAssetsPaise, masked, Modifier.weight(1f))
                        Figure("Total liabilities", nw.totalLiabilitiesPaise, masked, Modifier.weight(1f), fin.credit)
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StitchSectionHeader("Cash flow", actionLabel = "Full analysis", onActionClick = { onOpen("cash") })
                StitchHairline()
                Row(modifier = Modifier.fillMaxWidth()) {
                    Figure("Income", months.sumOf { it.incomePaise }, masked, Modifier.weight(1f), fin.income)
                    Figure("Expenses", months.sumOf { it.expensePaise }, masked, Modifier.weight(1f))
                    Figure("Saved", months.sumOf { it.savingsPaise }, masked, Modifier.weight(1f), fin.income)
                }
                StitchTonalBand {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // One month has no line to draw, so 1M shows it within the last six.
                        StitchCashFlowLines(if (range == 2 && months.size > 1) months else state.monthlyTrend, masked)
                        Row {
                            Text(
                                "Income (green) and expenses · Transfers excluded",
                                style = StitchTextStyles.bodySm,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (rate != null && !masked) {
                                Text("${percent(rate)} rate", style = StitchTextStyles.monoSm, color = if (rate >= 0) fin.income else fin.expense)
                            }
                        }
                    }
                }
            }
        }

        item {
            Column {
                StitchSectionHeader("Where it went", actionLabel = "Spending", onActionClick = { onOpen("spending") })
                StitchHairline()
                if (state.categoryBreakdown.isEmpty()) {
                    Text(
                        "No categorized spending in $monthName.",
                        style = StitchTextStyles.bodyMd,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
                state.categoryBreakdown.take(4).forEach { c ->
                    StitchListRow(
                        title = c.categoryName,
                        titleStyle = StitchTextStyles.bodyLg,
                        supporting = "${c.sharePercent}% of $monthName spending",
                        leading = { StitchDot(Color(c.colorHex)) },
                        trailing = { StitchAmount(c.amountPaise, masked) },
                        onClick = { onOpen("category:${c.categoryId.orEmpty()}") },
                        showBottomDivider = true
                    )
                }
            }
        }

        item {
            Column {
                StitchSectionHeader("Intelligence")
                StitchHairline()
                val health = state.healthReport
                StitchListRow(
                    title = "Financial health",
                    supporting = if (health.hasSufficientData) health.gradeLabel else "Needs a little more history",
                    onClick = { onOpen("health") },
                    trailing = {
                        if (health.hasSufficientData) Text("${health.overallScore} / 100", style = StitchTextStyles.monoMd, color = fin.income)
                        else StitchChevron()
                    },
                    showBottomDivider = true
                )
                ModuleRow("Opportunities", state.opportunities.size.let { if (it == 0) "Nothing needs a look this month" else "$it worth reviewing" }) { onOpen("opportunities") }
                ModuleRow("Savings analytics", "Savings rate and goal progress") { onOpen("savings") }
                ModuleRow("Income & savings", "Salary growth, PF and take-home") { onOpen("career") }
                ModuleRow(
                    "Debt & commitments",
                    state.intelligence?.let { "${it.debtSummary.cardUtilizationBps / 100}% card usage · Loans and bills" } ?: "Cards, loans and bills"
                ) { onOpen("debt") }
                ModuleRow("Tax planner", "Old and new regime compared") { onOpen("tax") }
                ModuleRow("Reports & exports", "PDF statements, CSV and JSON") { onOpen("exports") }
                ModuleRow("Annual summary · FY $fy", "Salary, payslips and EPF", onOpenSalary)
            }
        }
    }
}

private fun percent(value: Double) = String.format(Locale.US, "%.1f%%", value)

@Composable
private fun ModuleRow(title: String, supporting: String, onClick: () -> Unit) =
    StitchListRow(title = title, supporting = supporting, onClick = onClick, trailing = { StitchChevron() }, showBottomDivider = true)

@Composable
private fun Figure(label: String, paise: Long, masked: Boolean, modifier: Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant)
        StitchAmount(paise, masked, color = color, compact = true)
    }
}
