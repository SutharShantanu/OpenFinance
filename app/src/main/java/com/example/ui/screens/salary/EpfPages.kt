package com.example.ui.screens.salary

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.EpfContributionEntity
import com.example.domain.engine.EpfEpsEngine
import com.example.domain.engine.FinancialYear
import com.example.platform.detection.EpfoSms
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand

internal fun epfSource(entry: EpfContributionEntity): String = when {
    entry.isEstimated -> "Estimated"
    entry.source == "PASSBOOK_PDF" -> "EPFO passbook"
    entry.source == "EPFO_SMS" -> "EPFO SMS"
    entry.source == "SALARY_STRUCTURE" -> "Salary setup"
    else -> "Entered by you"
}

private fun openingDay(iso: String) = DateUtils.isoDayToMillis(iso)?.let(DateUtils::formatShortDate) ?: iso

@Composable
internal fun EpfPage(d: SalaryData, go: (String) -> Unit, onEditAccount: () -> Unit, onLog: () -> Unit) {
    val m = d.masked
    fun money(p: Long) = MoneyFormatter.formatPaise(p, m)
    val year = EpfEpsEngine.summarizeFinancialYear(d.currentYear, d.epf, d.currentMonth)
    val balance = d.pfBalance
    PageList("epf_page") {
        item {
            Note(d.pf?.uanLastFour?.let { "UAN ${maskedUan(it)} · kept on this phone" } ?: "UAN digits not added", Modifier.padding(bottom = 12.dp))
            if (balance != null) Band(
                "EPF balance, worked out", balance.totalPaise, m,
                note = "Opening ${money(balance.openingPaise)} on ${openingDay(balance.openingDate)}, plus recorded employee and employer EPF" +
                    (if (balance.withdrawnPaise > 0L) ", less ${money(balance.withdrawnPaise)} withdrawn" else "") + ". EPS and interest are not included.",
                figures = listOf("Employee EPF since" to money(balance.employeePaise), "Employer EPF since" to money(balance.employerPaise))
            ) else StitchTonalBand {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Balance unavailable", style = StitchTextStyles.headlineMd)
                    Note("Add an opening balance from your passbook to work out your EPF balance. Recorded contributions alone are not a balance.")
                    StitchTextAction("Add opening balance", onEditAccount)
                }
            }
            if (balance != null) Note("Counts once in your net worth. An EPF entry under Insights → Investments is kept, but not added on top.", Modifier.padding(top = 12.dp))
            if (balance != null && balance.monthsInsideOpening.isNotEmpty()) Note(
                "${balance.monthsInsideOpening.size} earlier recorded month${if (balance.monthsInsideOpening.size == 1) " is" else "s are"} taken as already inside the opening balance, so not added again.",
                Modifier.padding(top = 12.dp)
            )
        }
        item {
            StitchSectionHeader("Contributions in ${d.currentYear.label}", Modifier.padding(top = 20.dp))
            StitchHairline()
            StitchKeyValue("Employee EPF", year.totalEmployeeEpfPaise, m)
            StitchKeyValue("Employer EPF", year.totalEmployerEpfPaise, m)
            StitchKeyValue("EPS (pension)", year.totalEpsPaise, m)
            if (year.missingMonths.isNotEmpty()) Note("Not recorded: ${year.missingMonths.joinToString { DateUtils.formatShortMonth(it) }}", Modifier.padding(top = 8.dp), MaterialTheme.colorScheme.error)
            d.currentRecord?.let { Note("Salary setup expects Employee EPF ${money(it.employeeEpf())}, Employer EPF ${money(it.employerEpfPaise)} and EPS ${money(it.epsPaise)} a month.", Modifier.padding(top = 8.dp)) }
        }
        item {
            StitchSectionHeader("Manage & inspect", Modifier.padding(top = 20.dp))
            StitchHairline()
            LinkRow("Record a month", "Employee EPF, employer EPF and EPS separately", "epf_log", onLog)
            LinkRow("Contribution history", "${d.epf.size} month${if (d.epf.size == 1) "" else "s"} recorded", "epf_history") { go("epfHistory") }
            LinkRow("Annual PF summary", "By financial year", "epf_annual") { go("epfAnnual") }
            LinkRow("EPF account details", if (BuildConfig.DIRECT) "UAN digits, employer, EPFO SMS and withdrawals" else "UAN digits, employer and withdrawals", "epf_account") { go("epfAccount") }
        }
    }
}

@Composable
internal fun EpfHistoryPage(d: SalaryData, go: (String) -> Unit) {
    val years = FinancialYear.available(d.epf.map { it.monthKey } + d.epfo.contributions.map { it.monthKey }, d.now)
    val (fy, select) = rememberYear(years)
    val summary = EpfEpsEngine.summarizeFinancialYear(fy, d.epf, d.currentMonth)
    val rows = d.epf.filter { it.monthKey in fy }.sortedByDescending { it.monthKey }
    PageList("epf_history_page") {
        item {
            YearTabs(years, fy, select)
            if (rows.isEmpty()) Note("No contribution is recorded for ${fy.label}.", Modifier.padding(vertical = 20.dp))
            rows.forEach { row ->
                StitchListRow(
                    title = monthName(row.monthKey) + if (d.epf.count { it.monthKey == row.monthKey } > 1 && row.employerName.isNotBlank()) " · ${row.employerName}" else "",
                    supporting = "Employee EPF ${MoneyFormatter.formatPaise(row.employeeEpfPaise, d.masked)} · Employer EPF ${MoneyFormatter.formatPaise(row.employerEpfPaise, d.masked)} · EPS ${MoneyFormatter.formatPaise(row.epsPaise, d.masked)} · ${epfSource(row)}",
                    onClick = { go("epfMonth:${row.id}") }, showBottomDivider = true, trailing = { StitchChevron() }
                )
            }
            if (summary.missingMonths.isNotEmpty()) {
                StitchSectionHeader("Not recorded", Modifier.padding(top = 20.dp))
                StitchHairline()
                summary.missingMonths.reversed().forEach { StitchKeyValue(monthName(it), "No entry", MaterialTheme.colorScheme.error) }
                Note("Left empty on purpose. OpenFinance never fills in a contribution.", Modifier.padding(top = 8.dp))
            }
        }
        val sms = d.epfo.contributions.filter { it.monthKey in fy }
        if (sms.isNotEmpty()) item {
            StitchSectionHeader("Confirmed by EPFO SMS", Modifier.padding(top = 20.dp))
            Note("The SMS gives one amount for the month, without the split.", Modifier.padding(bottom = 8.dp))
            StitchHairline()
            sms.forEach { StitchListRow(monthName(it.monthKey), supporting = "SMS ${DateUtils.formatShortDate(it.atMillis)}", showBottomDivider = true, trailing = { StitchAmount(it.amountPaise, d.masked) }) }
        }
    }
}

@Composable
internal fun EpfMonthPage(entry: EpfContributionEntity?, d: SalaryData, onEdit: () -> Unit, onDelete: () -> Unit) {
    entry ?: return MissingPage()
    val m = d.masked
    PageList("epf_month_page") {
        item {
            Text(monthName(entry.monthKey), style = StitchTextStyles.headlineMd)
            Note("${epfSource(entry)}${entry.employerName.ifBlank { null }?.let { " · $it" }.orEmpty()}", Modifier.padding(bottom = 16.dp))
            StitchSectionHeader("EPF, your provident fund")
            StitchHairline()
            StitchKeyValue("Employee EPF", entry.employeeEpfPaise, m)
            StitchKeyValue("Employer EPF", entry.employerEpfPaise, m)
            if (entry.epfWagePaise > 0L) StitchKeyValue("EPF wage", entry.epfWagePaise, m)
            StitchSectionHeader("EPS, your pension", Modifier.padding(top = 20.dp))
            StitchHairline()
            StitchKeyValue("EPS", entry.epsPaise, m)
            if (entry.epsWagePaise > 0L) StitchKeyValue("EPS wage", entry.epsWagePaise, m)
            Note("EPS is a separate pension scheme. It is never part of your EPF balance.", Modifier.padding(top = 8.dp))
            if (entry.auditNote.isNotBlank()) {
                StitchSectionHeader("Note", Modifier.padding(top = 20.dp))
                Text(entry.auditNote, style = StitchTextStyles.bodyMd)
            }
            Note("Last changed ${DateUtils.formatShortDate(entry.updatedAt)}", Modifier.padding(top = 16.dp))
            Column(Modifier.padding(top = 24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                StitchPillButton("Edit", onEdit, Modifier.fillMaxWidth().testTag("epf_month_edit"))
                StitchTextAction("Delete this month", onDelete, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
internal fun EpfAnnualPage(d: SalaryData) {
    val m = d.masked
    val years = FinancialYear.available(d.epf.map { it.monthKey } + listOfNotNull(d.pf?.openingBalanceDate?.take(7)), d.now)
    val (fy, select) = rememberYear(years)
    val s = EpfEpsEngine.summarizeFinancialYear(fy, d.epf, d.currentMonth)
    val opening = d.pf?.openingBalanceDate?.takeIf { it.take(7) in fy }
    val withdrawn = d.pfWithdrawals.filter { FinancialYear.ofMillis(it.timestampMillis) == fy }.sumOf { it.amountPaise }
    PageList("epf_annual_page") {
        item {
            YearTabs(years, fy, select)
            Column(Modifier.padding(top = 16.dp)) {
                StitchSectionHeader("Contributions in ${fy.label}")
                StitchHairline()
                StitchKeyValue("Employee EPF", s.totalEmployeeEpfPaise, m)
                StitchKeyValue("Employer EPF", s.totalEmployerEpfPaise, m)
                StitchKeyValue("EPS (pension)", s.totalEpsPaise, m)
                StitchKeyValue("Months recorded", "${s.recordedMonths.size} of 12")
                if (s.missingMonths.isNotEmpty()) StitchKeyValue("Not recorded", s.missingMonths.joinToString { DateUtils.formatShortMonth(it).substringBefore(' ') }, MaterialTheme.colorScheme.error)
                if (s.hasEstimatedValues) StitchKeyValue("Estimated months", "${s.estimatedEntryCount}")
                StitchSectionHeader("Other movements", Modifier.padding(top = 20.dp))
                StitchHairline()
                if (opening != null) StitchKeyValue("Opening balance on ${openingDay(opening)}", d.pf.openingBalancePaise ?: 0L, m)
                StitchKeyValue("Withdrawn", withdrawn, m)
                StitchKeyValue("Interest", "Not recorded")
                Note(
                    (if (opening != null) "The opening balance is a starting point, not a contribution, so it isn't in the totals above. " else "") + "Interest is not guessed. Your EPFO passbook has the official figure.",
                    Modifier.padding(top = 8.dp)
                )
            }
        }
        if (s.employerBreakdown.size > 1) item {
            StitchSectionHeader("By employer", Modifier.padding(top = 20.dp))
            StitchHairline()
            s.employerBreakdown.forEach {
                StitchListRow(
                    it.employerName, supporting = "${it.monthCount} months · Employee EPF ${MoneyFormatter.formatPaise(it.employeeEpfPaise, m)} · Employer EPF ${MoneyFormatter.formatPaise(it.employerEpfPaise, m)} · EPS ${MoneyFormatter.formatPaise(it.epsPaise, m)}",
                    showBottomDivider = true
                )
            }
        }
    }
}

@Composable
internal fun EpfAccountPage(d: SalaryData) {
    val context = LocalContext.current
    val m = d.masked
    PageList("epf_account_page") {
        item {
            StitchSectionHeader("Account")
            StitchHairline()
            StitchKeyValue("UAN", maskedUan(d.pf?.uanLastFour))
            StitchKeyValue("Employer", d.pf?.establishmentName?.ifBlank { null } ?: d.currentRecord?.employerName ?: "Not added")
            StitchKeyValue("Opening balance", d.pf?.openingBalancePaise?.let { MoneyFormatter.formatPaise(it, m) } ?: "Not added")
            d.pf?.openingBalanceDate?.let { StitchKeyValue("Opening balance date", openingDay(it)) }
            Column(Modifier.padding(top = 16.dp)) {
                StitchTonalBand {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No connection to EPFO", style = StitchTextStyles.titleMd)
                        Note("OpenFinance never signs in to EPFO and never asks for your full UAN. The last four digits stay in the encrypted database, are shown masked, and are never used to unlock or verify anything.")
                    }
                }
            }
        }
        item {
            StitchSectionHeader("Balance from EPFO", Modifier.padding(top = 20.dp))
            StitchHairline()
            if (BuildConfig.DIRECT) StitchListRow(
                "Balance in the last EPFO SMS",
                supporting = d.epfo.balanceAtMillis?.let { "SMS from ${DateUtils.formatShortDate(it)}" } ?: "No EPFO balance SMS found",
                showBottomDivider = true, trailing = { d.epfo.balancePaise?.let { StitchAmount(it, m) } }
            )
            LinkRow("Ask EPFO by missed call", "From the mobile number linked to your UAN; EPFO replies by SMS", "epf_missed_call") {
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${EpfoSms.MISSED_CALL_NUMBER}")))
            }
        }
        item {
            StitchSectionHeader("Withdrawals", Modifier.padding(top = 20.dp))
            Note("Credits filed under PF Withdrawal in Activity.", Modifier.padding(bottom = 8.dp))
            StitchHairline()
            if (d.pfWithdrawals.isEmpty()) Note("None recorded.", Modifier.padding(vertical = 16.dp))
            d.pfWithdrawals.forEach { tx ->
                StitchListRow(tx.merchant.ifBlank { "PF withdrawal" }, supporting = DateUtils.formatShortDate(tx.timestampMillis), showBottomDivider = true, trailing = { StitchAmount(tx.amountPaise, m) })
            }
        }
    }
}
