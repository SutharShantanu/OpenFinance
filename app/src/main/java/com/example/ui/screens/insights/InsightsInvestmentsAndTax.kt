@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.insights

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CompoundingFrequency
import com.example.data.local.entity.FdPayoutMode
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.TaxRegime
import com.example.domain.engine.TaxProfileInputs
import com.example.ui.components.AmountText
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.DayBadge
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.SummaryList
import com.example.ui.components.SummaryRow
import com.example.ui.components.SummaryTone
import com.example.ui.components.largeText
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes
import kotlin.math.roundToInt

@Composable
internal fun SavingsRateDialog(target: com.example.domain.engine.AccountInterestEstimate, onSave: (AccountEntity, Int) -> Unit, onDismiss: () -> Unit) {
    var rate by remember(target.account.id) { mutableStateOf("%.2f".format(java.util.Locale.US, target.rateBps / 100.0)) }
    val bps = rate.toBigDecimalOrNull()?.takeIf { it.signum() >= 0 && it < java.math.BigDecimal(100) }?.movePointRight(2)?.toInt()
    com.example.ui.components.StitchFormSheet("Savings interest", onDismiss) {
        com.example.ui.components.StitchFormField("Rate for ${target.account.name} (% a year)", rate, { rate = it }, testTag = "interest_rate", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        if (bps == null) Text("Enter a rate from 0 to 99.99.", style = com.example.ui.components.StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.error)
        com.example.ui.screens.data.MainButton("Save rate", "form_save", enabled = bps != null) { onSave(target.account, bps!!) }
    }
}

@Composable
internal fun NetWorthMetricPill(
    label: String,
    paise: Long,
    accent: Color,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = ExpressiveShapes.CardMedium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            AmountText(
                paise = paise,
                masked = masked,
                color = accent,
                style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold),
                compact = true
            )
        }
    }
}

@Composable
internal fun AddEditInvestmentDialog(
    initial: InvestmentEntity?,
    onSave: (InvestmentEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var institution by remember { mutableStateOf(initial?.institution?.takeIf { it.isNotBlank() } ?: "EPFO") }
    var principalText by remember {
        mutableStateOf(initial?.let { MoneyFormatter.paiseToEditableString(it.principalPaise) }.orEmpty())
    }
    var rateText by remember {
        mutableStateOf(
            if (initial != null && initial.interestRateBps > 0) "%.2f".format(initial.interestRateBps / 100.0)
            else "8.25"
        )
    }
    var monthlyContribText by remember {
        mutableStateOf(if (initial != null && initial.monthlyContributionPaise > 0L) MoneyFormatter.paiseToEditableString(initial.monthlyContributionPaise) else "")
    }
    var employerContribText by remember {
        mutableStateOf(if (initial != null && initial.employerContributionPaise > 0L) MoneyFormatter.paiseToEditableString(initial.employerContributionPaise) else "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.Dialog,
        title = { Text(if (initial == null) "Add EPFO Investment" else "Edit EPFO Investment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account name (e.g. EPF Passbook)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text("Institution (EPFO)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = principalText,
                    onValueChange = { principalText = it },
                    label = { Text("Current / opening corpus (INR)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = { Text("Interest rate (% p.a.)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = monthlyContribText,
                    onValueChange = { monthlyContribText = it },
                    label = { Text("Your monthly contribution (INR)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = employerContribText,
                    onValueChange = { employerContribText = it },
                    label = { Text("Employer monthly PF (INR)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val principal = MoneyFormatter.parseNonNegativeRupeesToPaise(principalText) ?: 0L
                    val rateBps = ((rateText.toDoubleOrNull() ?: 8.25) * 100.0).roundToInt().coerceAtLeast(0)
                    val startMs = initial?.startMillis ?: System.currentTimeMillis()
                    val resolvedName = name.trim().ifBlank { "EPF Passbook" }
                    val base = initial ?: InvestmentEntity(name = resolvedName, principalPaise = principal)
                    onSave(
                        base.copy(
                            kind = InvestmentKind.EPF.name,
                            name = resolvedName,
                            institution = institution.trim().ifBlank { "EPFO" },
                            schemeCode = "",
                            principalPaise = principal,
                            currentValuePaise = principal,
                            interestRateBps = rateBps,
                            compounding = CompoundingFrequency.YEARLY.name,
                            payoutMode = FdPayoutMode.CUMULATIVE.name,
                            startMillis = startMs,
                            maturityMillis = null,
                            units = 0.0,
                            navPaise = 0L,
                            monthlyContributionPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(monthlyContribText) ?: 0L,
                            employerContributionPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(employerContribText) ?: 0L,
                            isTaxSaving = true
                        )
                    )
                },
                shapes = appButtonShapes()
            ) { Text("Save") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shapes = appButtonShapes()) { Text("Cancel") }
        }
    )
}

@Composable
internal fun TaxRegimeTab(
    state: InsightsUiState,
    onUpdateTaxInputs: (TaxProfileInputs) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val report = state.taxReport
    val selectedRegime = runCatching { TaxRegime.valueOf(state.taxInputs.preferredRegime) }
        .getOrDefault(TaxRegime.NEW)
    val activeBreakdown = if (selectedRegime == TaxRegime.NEW) report.newRegime else report.oldRegime
    val alternateBreakdown = if (selectedRegime == TaxRegime.NEW) report.oldRegime else report.newRegime
    var showEditDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = ExpressiveShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("INCOME TAX (${selectedRegime.label.uppercase()})", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        DayBadge("Save ${MoneyFormatter.formatCompactPaise(report.annualTaxSavingsPaise)}/yr", BadgeTone.Done)
                    }
                    Text(
                        text = "${report.recommendedRegime.label} saves more",
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Includes Salary / CTC, Savings Interest (₹${MoneyFormatter.formatCompactPaise(report.savingsInterestPaise).removePrefix("₹")}), EPF, NPS, and Home Loan interest.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    ExpressiveConnectedButtonGroup(
                        options = listOf(
                            ConnectedGroupOption(0, "New Regime", testTag = "tax_regime_new"),
                            ConnectedGroupOption(1, "Old Regime", testTag = "tax_regime_old")
                        ),
                        selected = if (selectedRegime == TaxRegime.NEW) 0 else 1,
                        onSelect = { idx ->
                            val picked = if (idx == 0) TaxRegime.NEW else TaxRegime.OLD
                            if (picked != selectedRegime) {
                                onUpdateTaxInputs(state.taxInputs.copy(preferredRegime = picked.name))
                            }
                        }
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = if (largeText()) 1 else 2
                    ) {
                        RegimeSummaryCard(
                            title = "New Regime",
                            taxPaise = report.newRegime.totalTaxPaise,
                            taxablePaise = report.newRegime.taxableIncomePaise,
                            selected = selectedRegime == TaxRegime.NEW,
                            recommended = report.recommendedRegime == TaxRegime.NEW,
                            masked = state.prefs.hideBalances,
                            modifier = Modifier.weight(1f)
                        )
                        RegimeSummaryCard(
                            title = "Old Regime",
                            taxPaise = report.oldRegime.totalTaxPaise,
                            taxablePaise = report.oldRegime.taxableIncomePaise,
                            selected = selectedRegime == TaxRegime.OLD,
                            recommended = report.recommendedRegime == TaxRegime.OLD,
                            masked = state.prefs.hideBalances,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    FilledTonalButton(
                        onClick = { showEditDialog = true },
                        shapes = appButtonShapes(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (selectedRegime == TaxRegime.NEW) "Edit Income & Tax Regime" else "Edit Income & Chapter VI-A Deductions")
                    }
                }
            }
        }

        if (selectedRegime == TaxRegime.NEW) {
            item {
                SectionHeader(title = "New Regime Deductions (Sec 115BAC)")
            }

            item {
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (report.newRegime.deductions.isEmpty()) {
                            Text(
                                "No salaried standard deduction applied yet (add salary or annual income to estimate).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            report.newRegime.deductions.forEach { d ->
                                val ratio = (d.claimedPaise.toFloat() / d.capPaise.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${d.section} · ${d.title}", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "${MoneyFormatter.formatCompactPaise(d.claimedPaise)} / ${MoneyFormatter.formatCompactPaise(d.capPaise)}",
                                            style = ExpressiveTextStyles.dataSmall,
                                            color = if (d.claimedPaise > 0) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ExpressiveWavyProgressBar(progress = ratio)
                                }
                            }
                        }
                        if (report.newRegime.rebate87aPaise > 0L) {
                            val rebateRatio = (report.newRegime.rebate87aPaise.toFloat() / 6_000_000f).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("87A · Sec 87A Rebate (up to ₹12L)", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        MoneyFormatter.formatCompactPaise(report.newRegime.rebate87aPaise),
                                        style = ExpressiveTextStyles.dataSmall,
                                        color = finColors.income
                                    )
                                }
                                ExpressiveWavyProgressBar(progress = rebateRatio)
                            }
                        }
                        Text(
                            "Chapter VI-A deductions (80C, 80CCD(1B), 80D, 80TTA, 24(b)) do not apply under New Regime; switch to Old Regime above if claiming them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item {
                SectionHeader(title = "Old Regime Deductions (80C / 80CCD / 80D / 80TTA / 24b)")
            }

            item {
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        report.oldRegime.deductions.forEach { d ->
                            val ratio = (d.claimedPaise.toFloat() / d.capPaise.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${d.section} · ${d.title}", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${MoneyFormatter.formatCompactPaise(d.claimedPaise)} / ${MoneyFormatter.formatCompactPaise(d.capPaise)}",
                                        style = ExpressiveTextStyles.dataSmall,
                                        color = if (d.claimedPaise > 0) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ExpressiveWavyProgressBar(progress = ratio)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Tax Breakdown")
        }

        item {
            SummaryList {
                fun m(p: Long) = if (state.prefs.hideBalances) "••••" else MoneyFormatter.formatPaise(p)
                SummaryRow("Annual Gross Income", m(activeBreakdown.grossIncomePaise))
                SummaryRow("${selectedRegime.label} Deductions", m(activeBreakdown.totalDeductionsPaise), tone = SummaryTone.Positive)
                SummaryRow("${selectedRegime.label} Taxable", m(activeBreakdown.taxableIncomePaise))
                if (activeBreakdown.rebate87aPaise > 0L || selectedRegime == TaxRegime.NEW) {
                    SummaryRow("${selectedRegime.label} Rebate (87A)", m(activeBreakdown.rebate87aPaise), tone = SummaryTone.Positive)
                }
                SummaryRow("${selectedRegime.label} Total Tax (incl. 4% cess)", m(activeBreakdown.totalTaxPaise), total = true)
                SummaryRow("${alternateBreakdown.regime.label} Taxable", m(alternateBreakdown.taxableIncomePaise))
                SummaryRow("${alternateBreakdown.regime.label} Total Tax (incl. 4% cess)", m(alternateBreakdown.totalTaxPaise))
            }
        }
    }

    if (showEditDialog) {
        EditTaxDeclarationsDialog(
            initial = state.taxInputs,
            onSave = { updated ->
                onUpdateTaxInputs(updated)
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false }
        )
    }
}

@Composable
private fun RegimeSummaryCard(
    title: String,
    taxPaise: Long,
    taxablePaise: Long,
    selected: Boolean,
    recommended: Boolean,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = ExpressiveShapes.CardMedium,
        color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                val badge = when {
                    selected -> "Selected"
                    recommended -> "Best"
                    else -> null
                }
                if (badge != null) DayBadge(badge, BadgeTone.Done)
            }
            AmountText(paise = taxPaise, masked = masked, style = ExpressiveTextStyles.numeralMedium)
            Text(
                "Taxable ${if (masked) "••••" else MoneyFormatter.formatCompactPaise(taxablePaise)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EditTaxDeclarationsDialog(
    initial: TaxProfileInputs,
    onSave: (TaxProfileInputs) -> Unit,
    onDismiss: () -> Unit
) {
    var preferredRegime by remember {
        mutableStateOf(
            runCatching { TaxRegime.valueOf(initial.preferredRegime) }.getOrDefault(TaxRegime.NEW)
        )
    }
    var annualOverride by remember { mutableStateOf(if (initial.annualIncomeOverridePaise > 0) MoneyFormatter.paiseToEditableString(initial.annualIncomeOverridePaise) else "") }
    var extra80c by remember { mutableStateOf(if (initial.extra80cPaise > 0) MoneyFormatter.paiseToEditableString(initial.extra80cPaise) else "") }
    var nps80ccd by remember { mutableStateOf(if (initial.nps80ccd1bPaise > 0) MoneyFormatter.paiseToEditableString(initial.nps80ccd1bPaise) else "") }
    var health80d by remember { mutableStateOf(if (initial.health80dPaise > 0) MoneyFormatter.paiseToEditableString(initial.health80dPaise) else "") }
    var homeLoan24b by remember { mutableStateOf(if (initial.homeLoan24bPaise > 0) MoneyFormatter.paiseToEditableString(initial.homeLoan24bPaise) else "") }
    var isSenior by remember { mutableStateOf(initial.isSeniorCitizen) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.Dialog,
        title = { Text("Tax Profile & Regime") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveConnectedButtonGroup(
                    options = listOf(
                        ConnectedGroupOption(0, "New Regime"),
                        ConnectedGroupOption(1, "Old Regime")
                    ),
                    selected = if (preferredRegime == TaxRegime.NEW) 0 else 1,
                    onSelect = { idx ->
                        preferredRegime = if (idx == 0) TaxRegime.NEW else TaxRegime.OLD
                    }
                )
                OutlinedTextField(
                    value = annualOverride,
                    onValueChange = { annualOverride = it },
                    label = { Text("Annual Income Override (blank = Salary)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (preferredRegime == TaxRegime.OLD) {
                    OutlinedTextField(
                        value = extra80c,
                        onValueChange = { extra80c = it },
                        label = { Text("Extra Sec 80C (ELSS/LIC/PPF, INR)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nps80ccd,
                        onValueChange = { nps80ccd = it },
                        label = { Text("Sec 80CCD(1B) NPS (cap ₹50k)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = health80d,
                        onValueChange = { health80d = it },
                        label = { Text("Sec 80D Health Insurance (INR)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = homeLoan24b,
                        onValueChange = { homeLoan24b = it },
                        label = { Text("Sec 24(b) Home Loan Interest (INR)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isSenior, onCheckedChange = { isSenior = it })
                        Text("Senior Citizen (60+ · 80TTB ₹50k)", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text(
                        "New Regime applies ₹75,000 Standard Deduction (salaried) and Sec 87A rebate up to ₹12L taxable income.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            preferredRegime = preferredRegime.name,
                            annualIncomeOverridePaise = MoneyFormatter.parseNonNegativeRupeesToPaise(annualOverride) ?: 0L,
                            extra80cPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(extra80c) ?: 0L,
                            nps80ccd1bPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(nps80ccd) ?: 0L,
                            health80dPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(health80d) ?: 0L,
                            homeLoan24bPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(homeLoan24b) ?: 0L,
                            isSeniorCitizen = isSenior
                        )
                    )
                },
                shapes = appButtonShapes()
            ) { Text("Calculate") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shapes = appButtonShapes()) { Text("Cancel") }
        }
    )
}
