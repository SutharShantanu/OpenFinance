@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.insights

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.CareerCtcSplit
import com.example.domain.engine.CareerMonthPoint
import com.example.domain.engine.SalaryCalculator
import com.example.ui.components.AmountText
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.DayBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.OdometerAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.largeText
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes
import kotlin.math.max

@Composable
internal fun CareerGrowthTab(
    state: InsightsUiState,
    onImportEpf: () -> Unit,
    onImportEpfoPassbook: (Uri) -> Unit = {},
    onOpenSalarySettings: () -> Unit
) {
    val report = state.careerReport
    val masked = state.prefs.hideBalances
    val finColors = LocalFinancialColors.current
    var growthAssumption by remember { mutableIntStateOf(12) }
    val passbookPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportEpfoPassbook(uri)
    }

    if (!report.hasData) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp)
                .testTag("career_tab"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EmptyStateCard(
                icon = Icons.Filled.Work,
                title = "No career or CTC data yet",
                subtitle = "Add your salary CTC, fixed in-hand, and PF in Settings > Salary & Income, or import your EPFO passbook PDF.",
                primaryActionLabel = "Add salary & CTC",
                onPrimaryAction = onOpenSalarySettings
            )
            OutlinedButton(
                onClick = { passbookPicker.launch(arrayOf("application/pdf")) },
                shapes = appButtonShapes()
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Import EPFO passbook PDF")
            }
        }
        return
    }

    val projections = remember(report.latestSalary, growthAssumption) {
        report.latestSalary?.let { SalaryCalculator.projectFutureCompensation(it, growthAssumption, years = 5) }.orEmpty()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("career_tab"),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Growth Card (CTC vs Actual Bank In-Hand + EPFO)
        item {
            Card(
                shape = ExpressiveShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val roleLabel = report.latestSalary?.designation?.takeIf { it.isNotBlank() }?.uppercase()
                            Text(
                                text = if (roleLabel != null) "ANNUAL CTC · $roleLabel" else "CAREER & COMP",
                                style = ExpressiveTextStyles.eyebrow,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (report.totalHikePercent != 0.0) {
                            DayBadge(
                                text = "${if (report.totalHikePercent > 0) "+" else ""}${report.totalHikePercent}% hike",
                                tone = if (report.totalHikePercent >= 0) BadgeTone.Done else BadgeTone.Urgent
                            )
                        }
                    }

                    OdometerAmountText(
                        paise = if (report.currentAnnualCtcPaise > 0L) report.currentAnnualCtcPaise else report.avgTotalBankMonthlyPaise * 12L,
                        masked = masked,
                        style = ExpressiveTextStyles.numeralLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (report.currentMonthlyCtcPaise > 0L) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                                Text(
                                    text = "Take-home ${report.actualTakeHomeRatioPercent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)) {
                                Text(
                                    text = "Bank + EPFO ${report.ctcToBankAndEpfoPercent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = if (largeText()) 1 else 2
                    ) {
                        CareerMiniStatTile(
                            label = if (report.monthsWithBankCredits > 0) "Avg Bank / mo" else "Expected In-Hand",
                            paise = report.avgBankInHandPaise,
                            sublabel = if (report.monthsWithBankCredits > 0) "${report.monthsWithBankCredits} mo matched" else "From salary setup",
                            masked = masked,
                            modifier = Modifier.weight(1f)
                        )
                        CareerMiniStatTile(
                            label = "CTC / mo",
                            paise = report.currentMonthlyCtcPaise,
                            sublabel = if (report.totalVariable12mPaise > 0L && !masked) {
                                "+${MoneyFormatter.formatCompactPaise(report.totalVariable12mPaise)} var/yr"
                            } else {
                                "Total cost basis"
                            },
                            masked = masked,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (report.retentionGapPaise > 0L && !masked) {
                        Text(
                            text = "${MoneyFormatter.formatCompactPaise(report.retentionGapPaise)}/mo gap between CTC and bank credit goes to EPFO, tax, variable pay & deductions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                        )
                    }
                }
            }
        }

        // 2. Where your monthly CTC goes (Bank In-Hand vs EPFO vs Variable vs Deductions)
        if (report.currentMonthlyCtcPaise > 0L) {
            item {
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Where each ₹ of CTC goes", style = MaterialTheme.typography.titleMediumEmphasized)
                            if (report.epfo.monthlyTotalPfPaise > 0L && !masked) {
                                Text(
                                    text = "True wealth ${MoneyFormatter.formatCompactPaise(report.effectiveMonthlyWealthPaise)}/mo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        CtcSplitBar(split = report.ctcSplit)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CtcLegendRow("Bank in-hand", report.ctcSplit.bankInHandPaise, report.ctcSplit.totalPaise, finColors.income, masked)
                            CtcLegendRow("EPFO (Emp + Employer)", report.ctcSplit.totalPfPaise, report.ctcSplit.totalPaise, MaterialTheme.colorScheme.primary, masked)
                            if (report.ctcSplit.variableMonthlyPaise > 0L) {
                                CtcLegendRow("Variable / Bonus", report.ctcSplit.variableMonthlyPaise, report.ctcSplit.totalPaise, MaterialTheme.colorScheme.tertiary, masked)
                            }
                            if (report.ctcSplit.taxAndDeductionsPaise > 0L) {
                                CtcLegendRow("Tax & other deductions", report.ctcSplit.taxAndDeductionsPaise, report.ctcSplit.totalPaise, MaterialTheme.colorScheme.outline, masked)
                            }
                        }
                    }
                }
            }
        }

        // 3. Monthly Bank In-Hand vs Monthly CTC chart
        if (report.monthlyTrend.isNotEmpty()) {
            item {
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("In-Hand Bank Credit vs CTC", style = MaterialTheme.typography.titleMediumEmphasized)
                        Text(
                            "Tap or scrub any month to compare bank cash received (plus variable pay) against monthly CTC.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        InHandVsCtcChart(points = report.monthlyTrend, masked = masked)
                    }
                }
            }
        }

        // 4. EPFO & Retirement Wealth
        item {
            val epfo = report.epfo
            Card(
                shape = ExpressiveShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Savings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text("EPFO & Retirement", style = MaterialTheme.typography.titleMediumEmphasized)
                                Text(
                                    text = if (epfo.hasTrackedEpf) epfo.name else "Estimated from salary PF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                        if (epfo.canImportFromSmsOrSalary) {
                            FilledTonalButton(onClick = onImportEpf, shapes = appButtonShapes()) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import")
                            }
                        } else {
                            DayBadge(
                                text = "${"%.2f".format(epfo.interestRateBps / 100.0)}% p.a.",
                                tone = BadgeTone.Done
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = if (epfo.financialYear.isNotBlank()) "EPF CORPUS · FY ${epfo.financialYear}" else "CURRENT EPFO CORPUS",
                                style = ExpressiveTextStyles.eyebrow,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                            )
                            AmountText(
                                paise = epfo.currentCorpusPaise,
                                masked = masked,
                                style = ExpressiveTextStyles.numeralLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        if (epfo.monthlyTotalPfPaise > 0L) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                                Text(
                                    text = if (masked) "+••••/mo" else "+${MoneyFormatter.formatCompactPaise(epfo.monthlyTotalPfPaise)}/mo",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (epfo.pensionBalancePaise > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EpfoMiniPill("Emp. share", epfo.employeeBalancePaise, "", masked, Modifier.weight(1f))
                            EpfoMiniPill("Employer", epfo.employerBalancePaise, "", masked, Modifier.weight(1f))
                            EpfoMiniPill("EPS pension", epfo.pensionBalancePaise, "", masked, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                                Text(
                                    text = if (masked) "EPF + EPS ••••" else "EPF + EPS ${MoneyFormatter.formatCompactPaise(epfo.totalWithPensionPaise)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            if (epfo.epfWageGrowthPercent > 0.0 && !masked) {
                                DayBadge(
                                    text = "Wage ${MoneyFormatter.formatCompactPaise(epfo.earliestEpfWagePaise)} → ${MoneyFormatter.formatCompactPaise(epfo.latestEpfWagePaise)} (+${epfo.epfWageGrowthPercent}%)",
                                    tone = BadgeTone.Done
                                )
                            }
                            if (epfo.totalWithdrawalsPaise > 0L && !masked) {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.errorContainer) {
                                    Text(
                                        text = "Claimed ${MoneyFormatter.formatCompactPaise(epfo.totalWithdrawalsPaise)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (epfo.monthlyTotalPfPaise > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EpfoMiniPill("Emp / mo", epfo.monthlyEmployeePfPaise, "", masked, Modifier.weight(1f))
                            EpfoMiniPill("Empr / mo", epfo.monthlyEmployerPfPaise, "", masked, Modifier.weight(1f))
                            if (epfo.monthlyPensionPfPaise > 0L) {
                                EpfoMiniPill("EPS / mo", epfo.monthlyPensionPfPaise, "", masked, Modifier.weight(1f))
                            } else {
                                EpfoMiniPill("Yearly", epfo.annualTotalPfPaise, "/yr", masked, Modifier.weight(1f))
                            }
                        }
                    }

                    if (epfo.currentCorpusPaise > 0L || epfo.monthlyTotalPfPaise > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EpfoMiniPill("1Y est.", epfo.projected1YrPaise, "", masked, Modifier.weight(1f))
                            EpfoMiniPill("5Y est.", epfo.projected5YrPaise, "", masked, Modifier.weight(1f))
                            EpfoMiniPill("10Y est.", epfo.projected10YrPaise, "", masked, Modifier.weight(1f))
                        }
                    }

                    if (epfo.passbookEntries.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "PASSBOOK LEDGER (${epfo.passbookEntries.size})",
                                style = ExpressiveTextStyles.eyebrow,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
                            )
                            epfo.passbookEntries.take(6).forEach { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            entry.wageMonth,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (entry.isWithdrawal) MaterialTheme.colorScheme.errorContainer
                                            else MaterialTheme.colorScheme.surface
                                        ) {
                                            Text(
                                                text = if (entry.isWithdrawal) "Claim" else "CR",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (entry.isWithdrawal) MaterialTheme.colorScheme.onErrorContainer
                                                else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = when {
                                            masked -> "••••"
                                            entry.isWithdrawal -> "-${MoneyFormatter.formatCompactPaise(entry.totalContributionPaise)}"
                                            else -> "+${MoneyFormatter.formatCompactPaise(entry.totalContributionPaise)}"
                                        },
                                        style = ExpressiveTextStyles.dataSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = if (entry.isWithdrawal) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    } else if (epfo.recentContributions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "RECENT EPFO SMS CREDITS",
                                style = ExpressiveTextStyles.eyebrow,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
                            )
                            epfo.recentContributions.forEach { c ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        c.monthKey,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    AmountText(
                                        paise = c.amountPaise,
                                        masked = masked,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { passbookPicker.launch(arrayOf("application/pdf")) },
                        shapes = appButtonShapes(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (epfo.passbookEntries.isNotEmpty()) "Update EPFO passbook PDF" else "Import EPFO passbook PDF")
                    }
                }
            }
        }

        // 5. 5-Year Career Growth Projection
        if (projections.isNotEmpty()) {
            item {
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("5-Year CTC Projection", style = MaterialTheme.typography.titleMediumEmphasized)
                        }
                        ExpressiveConnectedButtonGroup(
                            options = listOf(
                                ConnectedGroupOption(8, "8%/yr"),
                                ConnectedGroupOption(12, "12%/yr"),
                                ConnectedGroupOption(15, "15%/yr"),
                                ConnectedGroupOption(20, "20%/yr")
                            ),
                            selected = growthAssumption,
                            onSelect = { growthAssumption = it }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0, 2, 4).forEach { idx ->
                                val item = projections.getOrNull(idx) ?: return@forEach
                                Surface(
                                    shape = ExpressiveShapes.CardCompact,
                                    color = if (idx == 4) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            "Year ${item.yearIndex}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = if (masked) "••••" else MoneyFormatter.formatCompactPaise(item.projectedAnnualCtcPaise),
                                            style = MaterialTheme.typography.titleSmallEmphasized,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = if (masked) "••••/mo" else "~${MoneyFormatter.formatCompactPaise(item.projectedMonthlyInHandPaise)}/mo",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Appraisal / Compensation Timeline
        if (report.milestones.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(
                        title = "Compensation timeline",
                        subtitle = if (report.cagrPercent > 0.0) "Overall growth ${report.cagrPercent}%" else null
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                    report.milestones.forEachIndexed { idx, m ->
                        Surface(
                            shape = ListStyle.Segmented.shapeFor(idx, report.milestones.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = m.record.designation.ifBlank { "Role" },
                                            style = MaterialTheme.typography.titleSmallEmphasized,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (m.incrementPercent != 0.0) {
                                            DayBadge(
                                                text = "${if (m.incrementPercent > 0) "+" else ""}${m.incrementPercent}%",
                                                tone = if (m.incrementPercent > 0) BadgeTone.Done else BadgeTone.Urgent
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${m.record.employerName} · ${DateUtils.formatShortDate(m.record.effectiveDateMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (masked) "Take-home ${m.takeHomePercent}%"
                                        else "In-hand ${MoneyFormatter.formatCompactPaise(m.monthlyInHandPaise)}/mo (${m.takeHomePercent}% of CTC)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (masked) "••••" else MoneyFormatter.formatCompactPaise(m.record.annualCtcPaise),
                                        style = MaterialTheme.typography.titleMediumEmphasized
                                    )
                                    Text(
                                        text = "CTC / yr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenSalarySettings,
                shapes = appButtonShapes(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Work, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Manage salary & appraisals in Settings")
            }
        }
    }
}

@Composable
private fun CareerMiniStatTile(
    label: String,
    paise: Long,
    sublabel: String,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = ExpressiveShapes.CardCompact,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier = modifier.semantics(mergeDescendants = true) {}
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            AmountText(paise = paise, masked = masked, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(sublabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EpfoMiniPill(
    label: String,
    paise: Long,
    suffix: String,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = ExpressiveShapes.CardCompact,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text = if (masked) "••••" else "${MoneyFormatter.formatCompactPaise(paise)}$suffix",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CtcSplitBar(split: CareerCtcSplit) {
    val finColors = LocalFinancialColors.current
    val total = split.totalPaise.toFloat()
    val segments = listOf(
        split.bankInHandPaise / total to finColors.income,
        split.totalPfPaise / total to MaterialTheme.colorScheme.primary,
        split.variableMonthlyPaise / total to MaterialTheme.colorScheme.tertiary,
        split.taxAndDeductionsPaise / total to MaterialTheme.colorScheme.outline
    ).filter { it.first > 0.01f }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        segments.forEach { (weight, color) ->
            Box(
                modifier = Modifier
                    .weight(weight.coerceAtLeast(0.02f))
                    .height(14.dp)
                    .background(color)
            )
        }
    }
}

@Composable
private fun CtcLegendRow(
    label: String,
    paise: Long,
    totalPaise: Long,
    color: Color,
    masked: Boolean
) {
    val pct = ((paise * 100f) / totalPaise.coerceAtLeast(1L)).toInt()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(color, CircleShape)
            )
            Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = if (masked) "$pct%" else "${MoneyFormatter.formatCompactPaise(paise)}/mo · $pct%",
            style = ExpressiveTextStyles.dataSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InHandVsCtcChart(
    points: List<CareerMonthPoint>,
    masked: Boolean
) {
    val finColors = LocalFinancialColors.current
    val ctcColor = MaterialTheme.colorScheme.outlineVariant
    val bankColor = finColors.income
    val varColor = MaterialTheme.colorScheme.tertiary
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxVal = points.maxOfOrNull { max(it.monthlyCtcPaise, it.totalBankReceivedPaise) }?.coerceAtLeast(1L) ?: 1L
    var selected by remember(points.size) { mutableStateOf<Int?>(null) }
    val haptic = LocalHapticFeedback.current
    var widthPx by remember { mutableStateOf(0f) }
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = ExpressiveTextStyles.dataSmall.copy(color = labelColor)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(8.dp).background(ctcColor, CircleShape))
                Text("CTC/mo", style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(8.dp).background(bankColor, CircleShape))
                Text("Bank in-hand", style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(8.dp).background(varColor, CircleShape))
                Text("Variable", style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }

        Box(Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 54.dp)
                    .height(152.dp)
                    .onSizeChanged { widthPx = it.width.toFloat() }
                    .pointerInput(points.size, selected) {
                        detectTapGestures { pos ->
                            val i = (pos.x / size.width.toFloat() * points.size).toInt().coerceIn(0, points.lastIndex)
                            val next = if (i == selected) null else i
                            if (next != selected) {
                                if (next != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selected = next
                            }
                        }
                    }
                    .pointerInput(points.size) {
                        detectHorizontalDragGestures(
                            onDragStart = { pos ->
                                val i = (pos.x / size.width.toFloat() * points.size).toInt().coerceIn(0, points.lastIndex)
                                if (i != selected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selected = i
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                val i = (change.position.x / size.width.toFloat() * points.size).toInt().coerceIn(0, points.lastIndex)
                                if (i != selected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selected = i
                                }
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                val topPad = 10.dp.toPx()
                val usableH = h - topPad
                val slotW = w / points.size
                val barW = (slotW * 0.28f).coerceIn(6.dp.toPx(), 18.dp.toPx())
                val gap = 2.dp.toPx()

                listOf(0f, 0.5f, 1f).forEach { f ->
                    val y = h - usableH * f
                    drawLine(ctcColor.copy(alpha = if (f == 0f) 0.9f else 0.35f), Offset(0f, y), Offset(w, y), 1.dp.toPx())
                }

                points.forEachIndexed { idx, p ->
                    val cx = slotW * idx + slotW / 2f
                    val alpha = if (selected == null || selected == idx) 1f else 0.35f
                    val ctcH = (p.monthlyCtcPaise.toFloat() / maxVal) * usableH
                    val bankH = (p.actualBankInHandPaise.toFloat() / maxVal) * usableH
                    val varH = (p.variablePayPaise.toFloat() / maxVal) * usableH

                    drawRoundRect(
                        color = ctcColor.copy(alpha = alpha),
                        topLeft = Offset(cx - barW - gap / 2f, h - ctcH),
                        size = Size(barW, ctcH.coerceAtLeast(2.dp.toPx())),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                    if (bankH > 0f) {
                        drawRoundRect(
                            color = bankColor.copy(alpha = alpha),
                            topLeft = Offset(cx + gap / 2f, h - bankH),
                            size = Size(barW, bankH.coerceAtLeast(2.dp.toPx())),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                    }
                    if (varH > 0f) {
                        drawRoundRect(
                            color = varColor.copy(alpha = alpha),
                            topLeft = Offset(cx + gap / 2f, h - bankH - varH),
                            size = Size(barW, varH.coerceAtLeast(2.dp.toPx())),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                    }
                }

                // Draw top axis label once
                if (!masked && maxVal > 1L) {
                    val txt = textMeasurer.measure(MoneyFormatter.formatCompactPaise(maxVal), axisStyle)
                    drawText(txt, topLeft = Offset(0f, 0f))
                }
            }

            selected?.let { idx ->
                val p = points[idx]
                val anchorX = widthPx * (idx + 0.5f) / points.size
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = 3.dp,
                    modifier = Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0))
                        layout(constraints.maxWidth, placeable.height) {
                            placeable.place((anchorX - placeable.width / 2f).toInt().coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0)), 0)
                        }
                    }
                ) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(p.fullLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        val ctcStr = if (masked) "••••" else MoneyFormatter.formatCompactPaise(p.monthlyCtcPaise)
                        val bankStr = if (masked) "••••" else MoneyFormatter.formatCompactPaise(p.actualBankInHandPaise)
                        Text("CTC $ctcStr · Bank $bankStr (${p.takeHomePercentOfCtc}%)", style = ExpressiveTextStyles.dataSmall)
                        if (p.variablePayPaise > 0L) {
                            val varStr = if (masked) "••••" else MoneyFormatter.formatCompactPaise(p.variablePayPaise)
                            Text("Variable +$varStr", style = ExpressiveTextStyles.dataSmall)
                        }
                    }
                }
            }
        }

        // X-axis month labels
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEachIndexed { idx, p ->
                val show = points.size <= 7 || idx % 2 == 0 || idx == points.lastIndex || idx == selected
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (show) {
                        Text(
                            text = p.shortLabel,
                            style = ExpressiveTextStyles.dataSmall,
                            color = if (selected == idx) MaterialTheme.colorScheme.primary else labelColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
