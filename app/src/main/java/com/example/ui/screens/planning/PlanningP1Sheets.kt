@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.planning

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.SavingsGoalEntity
import com.example.domain.engine.DetectedRecurringCandidate
import com.example.domain.engine.EnvelopeBudgetSummary
import com.example.domain.engine.PlanningEngine
import com.example.domain.engine.SafeToSpendSummary
import com.example.domain.engine.SubscriptionPriceAlert
import com.example.ui.components.AmountText
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.DayBadge
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.OdometerAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.SummaryList
import com.example.ui.components.SummaryRow
import com.example.ui.components.SummaryTone
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes
import kotlin.math.roundToInt

@Composable
internal fun SafeToSpendCard(
    summary: SafeToSpendSummary,
    masked: Boolean
) {
    val finColors = LocalFinancialColors.current
    Card(
        shape = ExpressiveShapes.CardLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SAFE TO SPEND THIS MONTH", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.onPrimaryContainer)
                DayBadge("${MoneyFormatter.formatCompactPaise(summary.dailyAllowancePaise)}/day · ${summary.daysRemainingInMonth}d", BadgeTone.Done)
            }
            OdometerAmountText(
                paise = summary.safeToSpendPaise,
                masked = masked,
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = ExpressiveShapes.CardCompact,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Liquid balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AmountText(paise = summary.liquidBalancePaise, masked = masked, color = finColors.income, style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold))
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = ExpressiveShapes.CardCompact,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Reserved bills (${summary.upcomingItemsCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AmountText(paise = summary.upcomingBillsThisMonthPaise, masked = masked, color = finColors.warning, style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}

@Composable
internal fun EnvelopeSummaryCard(
    envelope: EnvelopeBudgetSummary,
    masked: Boolean
) {
    if (envelope.envelopesCount == 0 && envelope.monthlyIncomeBaselinePaise <= 0L) return
    val ratio = (envelope.totalAllocatedPaise.toFloat() / envelope.monthlyIncomeBaselinePaise.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    Card(
        shape = ExpressiveShapes.CardLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ENVELOPE ALLOCATION", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                Text("${envelope.envelopesCount} envelopes", style = MaterialTheme.typography.labelMedium)
            }
            ExpressiveWavyProgressBar(progress = ratio)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Allocated ${if (masked) "••••" else MoneyFormatter.formatCompactPaise(envelope.totalAllocatedPaise)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    if (envelope.unallocatedPaise >= 0L) {
                        "Unassigned ${if (masked) "••••" else MoneyFormatter.formatCompactPaise(envelope.unallocatedPaise)}"
                    } else {
                        "Over-allocated by ${if (masked) "••••" else MoneyFormatter.formatCompactPaise(-envelope.unallocatedPaise)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (envelope.unallocatedPaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun GoalPlannerDialog(
    goal: SavingsGoalEntity,
    masked: Boolean,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Monte Carlo, 1 = Save vs Loan
    val defaultContrib = remember(goal.id) {
        val months = ((goal.deadlineMillis - System.currentTimeMillis()).coerceAtLeast(30L * 86_400_000L) / (30.4375 * 86_400_000.0)).coerceAtLeast(1.0)
        val needed = ((goal.targetAmountPaise - goal.savedAmountPaise).coerceAtLeast(0L) / months).toLong()
        MoneyFormatter.paiseToEditableString(needed.coerceAtLeast(1_000_00L))
    }
    var monthlyContribText by remember(goal.id) { mutableStateOf(defaultContrib) }
    var expectedReturnText by remember { mutableStateOf("8.5") }
    var volatilityText by remember { mutableStateOf("10.0") }

    var loanRateText by remember { mutableStateOf("11.5") }
    var loanTenureText by remember { mutableStateOf("24") }

    val contribPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(monthlyContribText) ?: 0L
    val expReturn = (expectedReturnText.toDoubleOrNull() ?: 8.0).coerceIn(0.0, 30.0)
    val volPct = (volatilityText.toDoubleOrNull() ?: 10.0).coerceIn(0.0, 50.0)

    val mcResult = remember(goal.id, contribPaise, expReturn, volPct) {
        PlanningEngine.simulateGoalMonteCarlo(
            goal = goal,
            monthlyContributionPaise = contribPaise,
            expectedAnnualReturnPct = expReturn,
            annualVolatilityPct = volPct
        )
    }

    val loanBps = ((loanRateText.toDoubleOrNull() ?: 11.5) * 100.0).roundToInt().coerceIn(100, 4800)
    val loanMonths = (loanTenureText.toIntOrNull() ?: 24).coerceIn(3, 120)
    val saveVsLoan = remember(goal.id, loanBps, loanMonths) {
        PlanningEngine.compareGoalSaveVsLoan(goal, loanInterestRateBps = loanBps, tenureMonths = loanMonths)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.Dialog,
        title = { Text("Goal Simulator · ${goal.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveConnectedButtonGroup(
                    options = listOf(
                        ConnectedGroupOption(0, "Probability"),
                        ConnectedGroupOption(1, "Save vs Loan")
                    ),
                    selected = mode,
                    onSelect = { mode = it }
                )

                if (mode == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Success Probability (1,000 runs)", style = MaterialTheme.typography.labelLarge)
                        DayBadge(
                            "${mcResult.probabilityPercent}%",
                            if (mcResult.probabilityPercent >= 75) BadgeTone.Done else if (mcResult.probabilityPercent >= 45) BadgeTone.Soon else BadgeTone.Urgent
                        )
                    }
                    OutlinedTextField(
                        value = monthlyContribText,
                        onValueChange = { monthlyContribText = it },
                        label = { Text("Monthly SIP / saving (INR)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = expectedReturnText,
                            onValueChange = { expectedReturnText = it },
                            label = { Text("Return % p.a.") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = volatilityText,
                            onValueChange = { volatilityText = it },
                            label = { Text("Volatility %") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    SummaryList {
                        fun m(p: Long) = if (masked) "••••" else MoneyFormatter.formatPaise(p)
                        SummaryRow("Months left", "${mcResult.monthsRemaining}")
                        SummaryRow("Conservative (P10)", m(mcResult.p10ConservativePaise))
                        SummaryRow("Median outcome (P50)", m(mcResult.medianFinalPaise), tone = SummaryTone.Positive)
                        SummaryRow("Optimistic (P90)", m(mcResult.p90OptimisticPaise))
                        SummaryRow("Needed for ~85% odds", "${m(mcResult.suggestedMonthlyPaise)}/mo", total = true)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = loanRateText,
                            onValueChange = { loanRateText = it },
                            label = { Text("Loan rate % p.a.") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = loanTenureText,
                            onValueChange = { loanTenureText = it },
                            label = { Text("Tenure (mo)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    SummaryList {
                        fun m(p: Long) = if (masked) "••••" else MoneyFormatter.formatPaise(p)
                        SummaryRow("Goal shortfall", m(saveVsLoan.shortfallPaise))
                        SummaryRow("Buy now via Loan EMI", "${m(saveVsLoan.loanEmiPaise)}/mo")
                        SummaryRow("Total Loan Interest", m(saveVsLoan.totalLoanInterestPaise), tone = SummaryTone.Error)
                        SummaryRow("Save first monthly", "${m(saveVsLoan.saveMonthlyRequiredPaise)}/mo")
                        SummaryRow("Net Advantage of Saving", m(saveVsLoan.netSaveAdvantagePaise), tone = SummaryTone.Positive, total = true)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shapes = appButtonShapes()) { Text("Done") }
        }
    )
}

@Composable
internal fun SubscriptionDetectionAndPriceAlertsSection(
    candidates: List<DetectedRecurringCandidate>,
    priceAlerts: List<SubscriptionPriceAlert>,
    masked: Boolean,
    onAcceptCandidate: (DetectedRecurringCandidate) -> Unit,
    onDismissCandidate: (String) -> Unit,
    onDismissPriceAlert: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (priceAlerts.isNotEmpty()) {
            SectionHeader(title = "Price-change alerts (${priceAlerts.size})")
            priceAlerts.forEach { alert ->
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Text(
                                "${alert.title} increased +${alert.percentChange}%",
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onDismissPriceAlert(alert.key) }) { Text("Dismiss") }
                        }
                        Text(
                            if (masked) "Amount jumped vs prior charge."
                            else "Rose from ${MoneyFormatter.formatPaise(alert.previousAmountPaise)} to ${MoneyFormatter.formatPaise(alert.latestAmountPaise)} (+${MoneyFormatter.formatPaise(alert.deltaPaise)}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        if (candidates.isNotEmpty()) {
            SectionHeader(title = "Detected subscriptions (${candidates.size})")
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                candidates.forEachIndexed { idx, c ->
                    ExpressiveSegmentedItem(
                        index = idx,
                        count = candidates.size,
                        overline = "${c.frequency.label.uppercase()} · ${c.occurrences} CHARGES",
                        headline = c.title,
                        supporting = "~${if (masked) "••••" else MoneyFormatter.formatPaise(c.estimatedAmountPaise)} · Auto-detected from history",
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                FilledTonalButton(onClick = { onAcceptCandidate(c) }, shapes = appButtonShapes()) { Text("Track") }
                                TextButton(onClick = { onDismissCandidate(c.key) }) { Text("Ignore") }
                            }
                        }
                    )
                }
            }
        }
    }
}
