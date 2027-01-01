package com.example.ui.screens.salary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.IncomeSourceEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.PfAccountEntity
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.domain.engine.EpfEpsEngine
import com.example.domain.engine.IncomeEngine
import com.example.domain.engine.IncomeSourceKind
import com.example.domain.engine.LedgerValidationResult
import com.example.domain.engine.LedgerValidator
import com.example.domain.engine.PayFrequency
import com.example.domain.engine.SalaryCalculator
import com.example.domain.engine.SalaryComponent
import com.example.domain.engine.SalaryComponentGroup
import com.example.domain.engine.SalaryComponentKind
import com.example.domain.engine.SalaryComponentPeriod
import com.example.domain.engine.SalaryEngine
import com.example.domain.engine.VariablePayFrequency
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchAmountInput
import com.example.ui.components.StitchDateField
import com.example.ui.components.StitchDropdownField
import com.example.ui.components.StitchFieldPair
import com.example.ui.components.StitchFormField
import com.example.ui.components.StitchFormSheet
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchSwitchRow
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.components.shortLabel

internal val DECIMAL = KeyboardOptions(keyboardType = KeyboardType.Decimal)
internal val NUMBER = KeyboardOptions(keyboardType = KeyboardType.Number)

/** Exact rupees and paise, ready to edit. */
internal fun editable(paise: Long?): String = paise?.let(MoneyFormatter::paiseToEditableString).orEmpty()

@Composable
internal fun FormError(message: String?) {
    if (message != null) Text(
        message, style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag("form_error").semantics { liveRegion = LiveRegionMode.Assertive }
    )
}

@Composable
internal fun FormButtons(save: String, onSave: () -> Unit, onCancel: () -> Unit) = Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    StitchFieldPair(
        { StitchPillButton("Cancel", onCancel, it, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface) },
        { StitchPillButton(save, onSave, it.testTag("form_save")) }
    )
}

@Composable
private fun TwoFields(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp), content = content)

/** Months around today, newest first, always including [selected]. */
private fun monthChoices(selected: String, now: Long, ahead: Int): List<Pair<String, String>> {
    val current = DateUtils.currentMonthKey(now)
    return ((ahead downTo -36).map { DateUtils.shiftMonthKey(current, it) } + selected).distinct().sortedDescending().map { it to monthName(it) }
}

/** A salary record whose monthly figures come from [components]. One-time pay counts in the CTC only. */
internal fun SalaryRecordEntity.withComponents(components: List<SalaryComponent>, inHandOverride: Long?): SalaryRecordEntity {
    val b = SalaryEngine.computeStructureBreakdown(components)
    return copy(
        componentsJson = SalaryEngine.encodeComponents(components),
        monthlyGrossPaise = b.monthlyGrossEarningsPaise,
        fixedCompensationPaise = b.monthlyFixedEarningsPaise * 12L,
        variableCompensationPaise = b.monthlyVariableEarningsPaise * 12L,
        annualCtcPaise = b.annualCtcPaise,
        actualInHandPaise = inHandOverride ?: b.estimatedMonthlyNetPaise,
        deductionsPaise = b.monthlyOtherDeductionsPaise,
        pfContributionPaise = b.monthlyEmployeeEpfPaise,
        employeeEpfPaise = b.monthlyEmployeeEpfPaise,
        employerEpfPaise = b.monthlyEmployerEpfPaise,
        epsPaise = b.monthlyEpsPaise
    )
}

/** Monthly figures typed in. The stored yearly figures change only when gross or variable pay does. */
internal fun SalaryRecordEntity.withMonthlyFigures(gross: Long, variableYear: Long, employeeEpf: Long, employerEpf: Long, eps: Long, deductions: Long, inHand: Long?): SalaryRecordEntity {
    val samePay = gross == monthlyGrossPaise && variableYear == variableCompensationPaise && annualCtcPaise > 0L
    return copy(
        monthlyGrossPaise = gross,
        fixedCompensationPaise = if (samePay) fixedCompensationPaise else gross * 12L,
        variableCompensationPaise = variableYear,
        annualCtcPaise = if (samePay) annualCtcPaise else gross * 12L + variableYear,
        actualInHandPaise = inHand ?: SalaryCalculator.calculateEstimatedMonthlyInHandPaise(gross, deductions, employeeEpf),
        deductionsPaise = deductions,
        pfContributionPaise = employeeEpf,
        employeeEpfPaise = employeeEpf,
        employerEpfPaise = employerEpf,
        epsPaise = eps
    )
}

/**
 * Salary setup. [existing] edits one record; [previous] is the record a new revision starts from, which stays
 * as it was.
 */
@Composable
internal fun SalaryFormSheet(existing: SalaryRecordEntity?, previous: SalaryRecordEntity?, onSave: (SalaryRecordEntity) -> Unit, onDismiss: () -> Unit) {
    val start = existing ?: previous
    val startComponents = remember { start?.let { SalaryEngine.decodeComponents(it.componentsJson) }.orEmpty() }
    var mode by remember { mutableIntStateOf(if (startComponents.isNotEmpty() || start == null) 0 else 1) }
    var employer by remember { mutableStateOf(start?.employerName.orEmpty()) }
    var designation by remember { mutableStateOf(start?.designation.orEmpty()) }
    var from by remember { mutableStateOf(existing?.effectiveDateMillis ?: System.currentTimeMillis()) }
    var payDay by remember { mutableStateOf((start?.payDayOfMonth ?: 3).toString()) }
    var sameMonth by remember { mutableStateOf(start?.paidInSameMonth ?: false) }
    var frequency by remember { mutableStateOf(start?.payFrequency ?: PayFrequency.MONTHLY.name) }
    var components by remember { mutableStateOf(startComponents) }
    var editing by remember { mutableStateOf<SalaryComponent?>(null) }
    var gross by remember { mutableStateOf(editable(start?.monthlyGrossPaise)) }
    var variable by remember { mutableStateOf(editable(start?.variableCompensationPaise)) }
    var employeeEpf by remember { mutableStateOf(editable(start?.employeeEpf()?.takeIf { it > 0L })) }
    var employerEpf by remember { mutableStateOf(editable(start?.employerEpfPaise?.takeIf { it > 0L })) }
    var eps by remember { mutableStateOf(editable(start?.epsPaise?.takeIf { it > 0L })) }
    var deductions by remember { mutableStateOf(editable(start?.deductionsPaise?.takeIf { it > 0L })) }
    var inHand by remember { mutableStateOf(editable(start?.actualInHandPaise)) }
    var ctc by remember { mutableStateOf(editable(start?.annualCtcPaise)) }
    var fixedPercent by remember { mutableStateOf("90") }
    var variableEvery by remember { mutableStateOf(VariablePayFrequency.QUARTERLY) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        error = null
        val day = payDay.toIntOrNull()
        if (employer.isBlank()) { error = "Enter your employer name."; return }
        if (day == null || day !in 1..31) { error = "Pay day must be between 1 and 31."; return }
        val amounts = listOf(employeeEpf, employerEpf, eps, deductions).map(SalaryCalculator::parseSumExpressionRupeesToPaise)
        val override = if (inHand.isBlank()) null else MoneyFormatter.parsePositiveRupeesToPaise(inHand) ?: run { error = "Enter a valid take-home amount, or leave it empty."; return }
        val base = (existing ?: SalaryRecordEntity(
            employerName = "", designation = "", effectiveDateMillis = from, monthlyGrossPaise = 0L, fixedCompensationPaise = 0L, variableCompensationPaise = 0L,
            annualCtcPaise = 0L, actualInHandPaise = 0L, deductionsPaise = 0L, pfContributionPaise = 0L
        )).copy(employerName = employer.trim(), designation = designation.trim().ifBlank { "Employee" }, effectiveDateMillis = from, payDayOfMonth = day, paidInSameMonth = sameMonth, payFrequency = frequency)
        if (mode != 0 && amounts.any { it == null }) { error = "EPF, EPS and deductions must be amounts of zero or more."; return }
        val filled = when (mode) {
            0 -> {
                if (components.none { it.kind.group == SalaryComponentGroup.EARNING }) { error = "Add at least one earning, such as basic salary."; return }
                // A take-home that only repeated the old estimate follows the new components.
                val oldEstimate = SalaryEngine.computeStructureBreakdown(startComponents).estimatedMonthlyNetPaise
                base.withComponents(components, override.takeUnless { startComponents.isNotEmpty() && it == oldEstimate })
            }
            1 -> {
                val g = MoneyFormatter.parsePositiveRupeesToPaise(gross) ?: run { error = "Enter a valid monthly gross salary."; return }
                val v = MoneyFormatter.parseNonNegativeRupeesToPaise(variable.ifBlank { "0" }) ?: run { error = "Variable pay must be zero or more."; return }
                base.withMonthlyFigures(g, v, amounts[0]!!, amounts[1]!!, amounts[2]!!, amounts[3]!!, override).copy(componentsJson = "[]")
            }
            else -> {
                val year = MoneyFormatter.parsePositiveRupeesToPaise(ctc) ?: run { error = "Enter a valid yearly CTC."; return }
                val percent = fixedPercent.toIntOrNull()?.takeIf { it in 1..100 } ?: run { error = "Fixed pay must be between 1 and 100%."; return }
                val c = SalaryCalculator.calculateFromAnnualCtc(year, percent, amounts[0]!!, amounts[3]!!, variableEvery)
                base.copy(
                    monthlyGrossPaise = c.monthlyFixedGrossPaise, fixedCompensationPaise = c.annualFixedPaise, variableCompensationPaise = c.annualVariablePaise,
                    annualCtcPaise = c.annualCtcPaise, actualInHandPaise = override ?: c.estimatedMonthlyInHandPaise, deductionsPaise = amounts[3]!!,
                    pfContributionPaise = amounts[0]!!, employeeEpfPaise = amounts[0]!!, employerEpfPaise = amounts[1]!!, epsPaise = amounts[2]!!, componentsJson = "[]",
                    notes = "$percent% fixed ÷ 12 · ${100 - percent}% ${variableEvery.label.lowercase()} variable"
                )
            }
        }
        val record = if (existing == null && previous != null) filled.copy(incrementPercentBps = SalaryCalculator.calculateIncrementPercentBps(previous.annualCtcPaise, filled.annualCtcPaise)) else filled
        val result = LedgerValidator.validateSalaryRecord(record)
        if (result is LedgerValidationResult.Invalid) { error = result.message; return }
        onSave(record)
    }

    StitchFormSheet(title = if (existing != null) "Edit salary" else if (previous != null) "New salary revision" else "Add salary", onDismiss = onDismiss) {
        if (existing == null && previous != null) Note("Starts from your current salary. The earlier record stays in your history.")
        StitchSectionHeader("Employer & credit")
        StitchFormField("Employer name", employer, { employer = it; error = null }, placeholder = "Company", testTag = "salary_employer")
        StitchFormField("Designation", designation, { designation = it }, placeholder = "Optional")
        TwoFields {
            StitchDateField("Applies from", from, { from = it }, Modifier.weight(1f))
            StitchFormField("Pay day", payDay, { payDay = it.filter(Char::isDigit).take(2); error = null }, Modifier.weight(1f), keyboardOptions = NUMBER)
        }
        val sample = monthName(DateUtils.currentMonthKey()).substringBefore(' ')
        StitchDropdownField(
            "$sample salary arrives in", listOf(true to sample, false to monthName(DateUtils.shiftMonthKey(DateUtils.currentMonthKey(), 1)).substringBefore(' ')),
            sameMonth, { sameMonth = it }, testTag = "salary_timing"
        )
        if (existing != null && sameMonth != existing.paidInSameMonth) Note(
            "Credits since ${monthName(DateUtils.monthKeyFromMillis(from))} will be compared with a different month. Bank entries and payslips don't change. To leave past months alone, add a revision instead."
        )
        StitchDropdownField("Paid", PayFrequency.entries.map { it.name to it.label }, frequency, { frequency = it })
        StitchSectionHeader("Pay", Modifier.padding(top = 12.dp))
        StitchUnderlineTabs(listOf(StitchTab("Components", "mode_components"), StitchTab("Monthly amounts", "mode_monthly"), StitchTab("From yearly CTC", "mode_ctc")), mode, { mode = it; error = null })
        if (mode == 0) {
            val b = SalaryEngine.computeStructureBreakdown(components)
            if (components.isEmpty()) Note("Add each line of your pay: basic, HRA, allowances, EPF, tax. Totals are worked out for you.", Modifier.padding(vertical = 8.dp))
            components.forEach { c ->
                StitchListRow(
                    c.name, supporting = listOfNotNull(
                        c.kind.label.takeIf { it != c.name }, c.period.label,
                        if (c.period == SalaryComponentPeriod.ONE_TIME) null else if (c.isRecurring) "Recurring" else "Not recurring",
                        if (c.isFixed) "Fixed" else "Variable"
                    ).joinToString(" · "),
                    onClick = { editing = c }, showBottomDivider = true, modifier = Modifier.testTag("salary_component"), trailing = { StitchAmount(c.amountPaise, false) }
                )
            }
            StitchTextAction("+ Add component", { editing = SalaryComponent(name = "", kind = SalaryComponentKind.BASIC, amountPaise = 0L) }, testTag = "component_add")
            if (components.isNotEmpty()) {
                StitchKeyValue("Monthly gross", b.monthlyGrossEarningsPaise, false)
                StitchKeyValue("Deductions a month", b.totalMonthlyDeductionsPaise, false)
                StitchKeyValue("Estimated take-home", b.estimatedMonthlyNetPaise, false)
                if (b.oneTimeEarningsPaise > 0L) StitchKeyValue("One-time pay", b.oneTimeEarningsPaise, false)
                StitchKeyValue("Yearly CTC", b.annualCtcPaise, false)
            }
        } else {
            if (mode == 1) TwoFields {
                StitchFormField("Monthly gross (₹)", gross, { gross = it; error = null }, Modifier.weight(1f), "0", keyboardOptions = DECIMAL, testTag = "salary_gross")
                StitchFormField("Variable a year (₹)", variable, { variable = it; error = null }, Modifier.weight(1f), "0", keyboardOptions = DECIMAL)
            } else {
                TwoFields {
                    StitchFormField("Yearly CTC (₹)", ctc, { ctc = it; error = null }, Modifier.weight(1.4f), "0", keyboardOptions = DECIMAL, testTag = "salary_ctc")
                    StitchFormField("Fixed %", fixedPercent, { fixedPercent = it.filter(Char::isDigit).take(3); error = null }, Modifier.weight(1f), keyboardOptions = NUMBER)
                }
                StitchDropdownField("Variable pay arrives", VariablePayFrequency.entries.map { it to it.label }, variableEvery, { variableEvery = it })
            }
            TwoFields {
                StitchFormField("Employee EPF (₹)", employeeEpf, { employeeEpf = it; error = null }, Modifier.weight(1f), "0", keyboardOptions = DECIMAL)
                StitchFormField("Employer EPF (₹)", employerEpf, { employerEpf = it; error = null }, Modifier.weight(1f), "0", keyboardOptions = DECIMAL)
            }
            TwoFields {
                StitchFormField("EPS pension (₹)", eps, { eps = it; error = null }, Modifier.weight(1f), "0", keyboardOptions = DECIMAL)
                StitchFormField("Tax, other cuts (₹)", deductions, { deductions = it; error = null }, Modifier.weight(1f), "0", keyboardOptions = DECIMAL)
            }
            if (startComponents.isNotEmpty()) Note("Saving from this tab replaces the component list of this record.", color = MaterialTheme.colorScheme.error)
        }
        StitchFormField("Take-home a month (₹, optional)", inHand, { inHand = it; error = null }, placeholder = "Worked out if left empty", keyboardOptions = DECIMAL, testTag = "salary_in_hand")
        FormError(error)
        FormButtons("Save salary", ::save, onDismiss)
    }
    editing?.let { c ->
        ComponentSheet(
            c, isNew = components.none { it.id == c.id },
            onSave = { updated -> components = if (components.any { it.id == updated.id }) components.map { if (it.id == updated.id) updated else it } else components + updated; editing = null; error = null },
            onRemove = { components = components.filterNot { it.id == c.id }; editing = null },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun ComponentSheet(component: SalaryComponent, isNew: Boolean, onSave: (SalaryComponent) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var kind by remember { mutableStateOf(component.kind) }
    var name by remember { mutableStateOf(component.name) }
    var amount by remember { mutableStateOf(if (isNew) "" else editable(component.amountPaise)) }
    var period by remember { mutableStateOf(component.period) }
    var fixed by remember { mutableStateOf(component.isFixed) }
    var recurring by remember { mutableStateOf(component.isRecurring) }
    var error by remember { mutableStateOf<String?>(null) }
    StitchFormSheet(title = if (isNew) "Add component" else "Edit component", onDismiss = onDismiss) {
        StitchAmountInput("Amount (INR)", amount, { amount = it; error = null }, testTag = "component_amount")
        StitchDropdownField("Type", SalaryComponentKind.entries.map { it to it.label }, kind, {
            if (name.isBlank() || name == kind.label) name = it.label
            kind = it
        }, testTag = "component_kind")
        StitchFormField("Name", name, { name = it; error = null }, placeholder = kind.label, testTag = "component_name")
        StitchDropdownField("Paid", SalaryComponentPeriod.entries.map { it to it.label }, period, { period = it; recurring = it != SalaryComponentPeriod.ONE_TIME }, testTag = "component_period")
        if (period != SalaryComponentPeriod.ONE_TIME) StitchSwitchRow("Repeats every period", recurring) { recurring = it }
        if (kind.group == SalaryComponentGroup.EARNING) StitchSwitchRow("Fixed amount", fixed) { fixed = it }
        Note(
            when {
                period == SalaryComponentPeriod.ONE_TIME -> "Counted once in the yearly CTC, never in monthly pay."
                kind.group == SalaryComponentGroup.EMPLOYER_BENEFIT -> "Part of the CTC, not of your take-home."
                kind.group == SalaryComponentGroup.DEDUCTION -> "Taken from gross before take-home."
                else -> "Part of your gross salary."
            }
        )
        FormError(error)
        FormButtons("Save component", {
            val paise = MoneyFormatter.parsePositiveRupeesToPaise(amount)
            if (paise == null) error = "Enter an amount above zero."
            else onSave(component.copy(name = name.trim().ifBlank { kind.label }, kind = kind, amountPaise = paise, period = period, isFixed = fixed, isRecurring = recurring && period != SalaryComponentPeriod.ONE_TIME))
        }, onDismiss)
        if (!isNew) StitchTextAction("Remove component", onRemove, color = MaterialTheme.colorScheme.error, testTag = "component_remove")
    }
}

private fun accountChoices(accounts: List<AccountEntity>, selected: String?): List<Pair<String?, String>> =
    listOf<Pair<String?, String>>(null to "Not chosen") + accounts.filter { !it.isArchived || it.id == selected }.map { it.id to it.shortLabel() }

@Composable
internal fun IncomeSourceForm(existing: IncomeSourceEntity?, accounts: List<AccountEntity>, onSave: (IncomeSourceEntity) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var kind by remember { mutableStateOf(IncomeSourceKind.entries.firstOrNull { it.name == existing?.kind } ?: IncomeSourceKind.FREELANCE) }
    var amount by remember { mutableStateOf(editable(existing?.expectedAmountPaise?.takeIf { it > 0L })) }
    var frequency by remember { mutableStateOf(existing?.frequency ?: RecurrenceFrequency.MONTHLY.name) }
    var day by remember { mutableStateOf((existing?.expectedDayOfMonth ?: 1).toString()) }
    var accountId by remember { mutableStateOf(existing?.accountId) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    StitchFormSheet(title = if (existing == null) "Add income source" else "Edit income source", onDismiss = onDismiss) {
        StitchAmountInput("Usual amount (INR, optional)", amount, { amount = it; error = null }, testTag = "income_amount")
        StitchFormField("Source name", name, { name = it; error = null }, placeholder = "Client, tenant or bank", testTag = "income_name")
        StitchDropdownField("Income type", IncomeSourceKind.entries.map { it to it.label }, kind, { kind = it }, testTag = "income_kind")
        TwoFields {
            StitchDropdownField("How often", RecurrenceFrequency.entries.map { it.name to it.label }, frequency, { frequency = it }, Modifier.weight(1f))
            StitchFormField("Usual day of month", day, { day = it.filter(Char::isDigit).take(2); error = null }, Modifier.weight(1f), keyboardOptions = NUMBER)
        }
        StitchDropdownField("Paid into", accountChoices(accounts, accountId), accountId, { accountId = it })
        StitchFormField("Notes (optional)", notes, { notes = it }, singleLine = false)
        if (kind == IncomeSourceKind.SALARY) Note(if (!BuildConfig.DIRECT) "Salary credits already in Activity are counted. When one arrives, link it instead of recording it again." else "Salary credits read from bank SMS are already counted. When one arrives, link it instead of recording it again.")
        FormError(error)
        FormButtons("Save source", {
            val paise = MoneyFormatter.parseNonNegativeRupeesToPaise(amount.ifBlank { "0" })
            val errors = if (paise == null) listOf("Enter a valid amount.") else IncomeEngine.validateSource(name, paise, day.toIntOrNull() ?: 0)
            if (errors.isNotEmpty()) error = errors.joinToString(" ")
            else onSave(
                (existing ?: IncomeSourceEntity(name = name.trim())).copy(
                    name = name.trim(), kind = kind.name, expectedAmountPaise = paise!!, frequency = frequency, expectedDayOfMonth = day.toInt(), accountId = accountId,
                    // Keep a category chosen earlier unless the type changed.
                    categoryId = existing?.categoryId?.takeIf { existing.kind == kind.name } ?: kind.defaultCategoryId,
                    notes = notes.trim()
                )
            )
        }, onDismiss)
    }
}

@Composable
internal fun ExpectedIncomeForm(source: IncomeSourceEntity, now: Long, onSave: (IncomeEntryEntity) -> Unit, onDismiss: () -> Unit) {
    var month by remember { mutableStateOf(DateUtils.currentMonthKey(now)) }
    var amount by remember { mutableStateOf(editable(source.expectedAmountPaise.takeIf { it > 0L })) }
    var error by remember { mutableStateOf<String?>(null) }
    val due = remember(month) {
        java.util.Calendar.getInstance().apply {
            timeInMillis = DateUtils.monthBounds(month).first
            set(java.util.Calendar.DAY_OF_MONTH, source.expectedDayOfMonth.coerceIn(1, getActualMaximum(java.util.Calendar.DAY_OF_MONTH)))
            set(java.util.Calendar.HOUR_OF_DAY, 12)
        }.timeInMillis
    }
    StitchFormSheet(title = "Expected from ${source.name}", onDismiss = onDismiss) {
        StitchAmountInput("Expected amount (INR)", amount, { amount = it; error = null }, testTag = "expected_amount")
        StitchDropdownField("Month", monthChoices(month, now, ahead = 12), month, { month = it })
        StitchKeyValue("Due", DateUtils.formatShortDate(due))
        Note("This doesn't change any balance until you record that it arrived.")
        FormError(error)
        FormButtons("Save", {
            val paise = MoneyFormatter.parsePositiveRupeesToPaise(amount)
            if (paise == null) error = "Enter an amount above zero."
            else onSave(IncomeEntryEntity(sourceId = source.id, periodKey = month, expectedAmountPaise = paise, expectedDateMillis = due, accountId = source.accountId))
        }, onDismiss)
    }
}

internal data class Receipt(val paise: Long, val accountId: String?, val dateMillis: Long, val notes: String, val existingTransactionId: String?)

@Composable
internal fun ReceiveIncomeForm(
    entry: IncomeEntryEntity, source: IncomeSourceEntity, accounts: List<AccountEntity>, transactions: List<TransactionEntity>, usedTransactions: Set<String>,
    onSave: (Receipt) -> Unit, onDismiss: () -> Unit
) {
    val remaining = (entry.expectedAmountPaise - entry.receivedAmountPaise).coerceAtLeast(0L)
    var amount by remember { mutableStateOf(editable(remaining)) }
    var accountId by remember { mutableStateOf(entry.accountId ?: source.accountId) }
    var date by remember { mutableStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val paise = MoneyFormatter.parsePositiveRupeesToPaise(amount)
    val duplicate = remember(paise, accountId, date, transactions) {
        paise?.let { IncomeEngine.findPotentialDuplicateTransaction(transactions.filter { tx -> tx.id !in usedTransactions }, it, date, accountId) }
    }
    StitchFormSheet(title = "Record money received", onDismiss = onDismiss) {
        StitchAmountInput("Received (INR)", amount, { amount = it; error = null }, testTag = "receipt_amount") {
            Note(if (paise != null && paise < remaining) "Partial payment. ${MoneyFormatter.formatPaise(remaining - paise)} stays due." else "${source.name} · ${MoneyFormatter.formatPaise(remaining)} due")
        }
        TwoFields {
            StitchDateField("Received on", date, { date = it }, Modifier.weight(1f))
            StitchDropdownField("Into account", accountChoices(accounts, accountId), accountId, { accountId = it }, Modifier.weight(1f))
        }
        StitchFormField("Notes (optional)", notes, { notes = it }, singleLine = false)
        if (duplicate != null) Text(
            "Already in your ledger: ${duplicate.merchant.ifBlank { "income" }}, ${DateUtils.formatShortDate(duplicate.timestampMillis)}, same amount. It will be linked, so the money isn't counted twice.",
            style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("receipt_duplicate").semantics { liveRegion = LiveRegionMode.Polite }
        ) else Note("Adds an income entry to your ledger.")
        FormError(error)
        FormButtons(if (duplicate != null) "Link it" else "Record", {
            if (paise == null) error = "Enter an amount above zero." else onSave(Receipt(paise, accountId, date, notes.trim(), duplicate?.id))
        }, onDismiss)
    }
}

@Composable
internal fun PayslipForm(
    draft: PayslipRecordEntity, now: Long, isNew: Boolean, canUnlock: Boolean, unlocking: Boolean, unlockError: String?,
    onUnlock: (String) -> Unit, onSave: (PayslipRecordEntity) -> Unit, onDismiss: () -> Unit
) {
    var month by remember(draft) { mutableStateOf(draft.monthKey) }
    var employer by remember(draft) { mutableStateOf(draft.employerName) }
    var notes by remember(draft) { mutableStateOf(draft.notes) }
    val labels = listOf("Gross (₹)", "Deductions (₹)", "Net salary (₹)", "Employee EPF (₹)", "Employer EPF (₹)", "EPS pension (₹)", "Variable pay (₹)", "Bonus (₹)", "Reimbursement (₹)")
    var values by remember(draft) {
        mutableStateOf(
            listOf(draft.grossPaise, draft.totalDeductionsPaise, draft.netPaise, draft.employeeEpfPaise, draft.employerEpfPaise, draft.epsPaise, draft.variablePaise, draft.bonusPaise, draft.reimbursementPaise).map(::editable)
        )
    }
    var password by remember { mutableStateOf("") }
    var error by remember(draft) { mutableStateOf<String?>(null) }
    StitchFormSheet(title = if (!isNew) "Edit payslip" else if (draft.localFilePath != null) "Check and save payslip" else "Add payslip", onDismiss = onDismiss) {
        if (canUnlock) {
            StitchSectionHeader("This PDF has a password")
            Note("It is used once to read the figures and is never stored. You can also type the figures yourself.")
            OutlinedTextField(
                password, { password = it }, label = { Text("PDF password") }, singleLine = true, isError = unlockError != null,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().testTag("payslip_password")
            )
            FormError(unlockError)
            if (unlocking) CircularProgressIndicator() else StitchTextAction("Unlock and read", { onUnlock(password) })
        } else if (isNew && draft.localFilePath != null) Note("Read from ${draft.localFileName.ifBlank { "your PDF" }}. Compare with the document; nothing is saved until you do.")
        StitchDropdownField("Pay month", monthChoices(month, now, ahead = 0), month, { month = it }, testTag = "payslip_month")
        StitchFormField("Employer", employer, { employer = it })
        labels.indices.chunked(2).forEach { pair ->
            TwoFields {
                pair.forEach { i ->
                    StitchFormField(labels[i], values[i], { v -> values = values.toMutableList().also { it[i] = v }; error = null }, Modifier.weight(1f), "Not given", keyboardOptions = DECIMAL, testTag = "payslip_field_$i")
                }
                if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        }
        StitchFormField("Notes (optional)", notes, { notes = it }, singleLine = false)
        val parsed = values.map { it.trim().ifEmpty { null }?.let(MoneyFormatter::parseNonNegativeRupeesToPaise) }
        val (g, ded, net) = parsed
        if (g != null && ded != null && net != null && g - ded != net) Note(
            "Gross less deductions is ${MoneyFormatter.formatPaise(g - ded)}, ${MoneyFormatter.formatPaise(kotlin.math.abs(g - ded - net))} away from the net salary. Check the figures, or save them as printed.",
            color = MaterialTheme.colorScheme.error
        )
        FormError(error)
        FormButtons("Save payslip", {
            val bad = values.indices.firstOrNull { values[it].isNotBlank() && parsed[it] == null }
            when {
                bad != null -> error = "${labels[bad].substringBefore(" (")} is not a valid amount."
                g == null && net == null -> error = "Enter the gross or the net salary."
                else -> onSave(
                    draft.copy(
                        monthKey = month, employerName = employer.trim(), notes = notes.trim(), grossPaise = g, totalDeductionsPaise = ded, netPaise = net, employeeEpfPaise = parsed[3],
                        employerEpfPaise = parsed[4], epsPaise = parsed[5], variablePaise = parsed[6], bonusPaise = parsed[7], reimbursementPaise = parsed[8], reviewedByUser = true
                    )
                )
            }
        }, onDismiss)
    }
}

@Composable
internal fun EpfContributionForm(existing: EpfContributionEntity?, defaultEmployer: String, recorded: List<EpfContributionEntity>, now: Long, onSave: (EpfContributionEntity) -> Unit, onDismiss: () -> Unit) {
    var month by remember { mutableStateOf(existing?.monthKey ?: DateUtils.shiftMonthKey(DateUtils.currentMonthKey(now), -1)) }
    var employer by remember { mutableStateOf(existing?.employerName ?: defaultEmployer) }
    val labels = listOf("Employee EPF (₹)", "Employer EPF (₹)", "EPS pension (₹)", "EPF wage (₹)", "EPS wage (₹)")
    var values by remember {
        mutableStateOf(listOf(existing?.employeeEpfPaise, existing?.employerEpfPaise, existing?.epsPaise, existing?.epfWagePaise, existing?.epsWagePaise).map { editable(it?.takeIf { p -> p > 0L }) })
    }
    var estimated by remember { mutableStateOf(existing?.isEstimated ?: false) }
    var note by remember { mutableStateOf(existing?.auditNote.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    @Composable
    fun androidx.compose.foundation.layout.RowScope.field(i: Int) =
        StitchFormField(labels[i], values[i], { v -> values = values.toMutableList().also { it[i] = v }; error = null }, Modifier.weight(1f), "0", keyboardOptions = DECIMAL, testTag = "epf_field_$i")
    StitchFormSheet(title = if (existing == null) "Record EPF and EPS" else "Edit EPF and EPS", onDismiss = onDismiss) {
        Note("Enter each part as shown in your passbook. EPF and pension are kept apart.")
        StitchDropdownField("Wage month", monthChoices(month, now, ahead = 0), month, { month = it })
        StitchFormField("Employer", employer, { employer = it })
        TwoFields { field(0); field(1) }
        TwoFields { field(2); androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
        TwoFields { field(3); field(4) }
        StitchSwitchRow("This is an estimate", estimated) { estimated = it }
        StitchFormField(if (existing != null) "Reason for the change" else "Note (optional)", note, { note = it }, singleLine = false, testTag = "epf_note")
        if (recorded.any { it.id != existing?.id && it.monthKey == month && it.employerName.equals(employer.trim(), ignoreCase = true) })
            Note("${monthName(month)} is already recorded for this employer. Saving adds a second entry, and both count.", color = MaterialTheme.colorScheme.error)
        FormError(error)
        FormButtons("Save", {
            val parsed = values.map { MoneyFormatter.parseNonNegativeRupeesToPaise(it.ifBlank { "0" }) }
            if (parsed.any { it == null }) error = "${labels[parsed.indexOfFirst { it == null }].substringBefore(" (")} is not a valid amount."
            else if (parsed.take(3).all { it == 0L }) error = "Enter at least one contribution."
            else {
                val entry = (existing ?: EpfContributionEntity(monthKey = month)).copy(
                    monthKey = month, employerName = employer.trim(), employeeEpfPaise = parsed[0]!!, employerEpfPaise = parsed[1]!!, epsPaise = parsed[2]!!,
                    epfWagePaise = parsed[3]!!, epsWagePaise = parsed[4]!!, isEstimated = estimated, auditNote = note.trim()
                )
                val errors = EpfEpsEngine.validateContribution(entry)
                if (errors.isNotEmpty()) error = errors.joinToString(" ")
                else if (existing != null && EpfEpsEngine.hasContributionChanged(existing, entry) && note.trim() == existing.auditNote.trim()) error = "Add a short reason for changing the amounts."
                else onSave(entry)
            }
        }, onDismiss)
    }
}

@Composable
internal fun PfAccountForm(existing: PfAccountEntity?, defaultEmployer: String, onSave: (PfAccountEntity) -> Unit, onDismiss: () -> Unit) {
    var hasOpening by remember { mutableStateOf(existing?.openingBalancePaise != null || existing == null) }
    var amount by remember { mutableStateOf(editable(existing?.openingBalancePaise)) }
    var date by remember { mutableStateOf(existing?.openingBalanceDate?.let(DateUtils::isoDayToMillis) ?: System.currentTimeMillis()) }
    var employer by remember { mutableStateOf(existing?.establishmentName?.ifBlank { null } ?: defaultEmployer) }
    // Saved digits are never put back on screen; typing replaces them.
    var digits by remember { mutableStateOf("") }
    var removeDigits by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val stored = existing?.uanLastFour?.takeUnless { removeDigits }
    StitchFormSheet(title = "PF details", onDismiss = onDismiss) {
        StitchSwitchRow("I know my balance on a date", hasOpening) { hasOpening = it; error = null }
        if (hasOpening) {
            StitchAmountInput("EPF balance (INR), without EPS", amount, { amount = it; error = null }, testTag = "pf_opening") {
                Note("Contributions from ${monthName(DateUtils.monthKeyFromMillis(date))} on are added to it. Earlier recorded months count as already inside it.")
            }
            StitchDateField("Balance on", date, { date = it })
        }
        StitchFormField("Employer (establishment)", employer, { employer = it })
        StitchFormField(
            "Last 4 digits of UAN (optional)", digits, { digits = it.filter(Char::isDigit).take(4); error = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            placeholder = if (stored != null) "Saved, ${maskedUan(stored)}" else "Not added", testTag = "pf_uan"
        )
        if (stored != null) StitchTextAction("Remove saved digits", { removeDigits = true; digits = "" })
        Note("Only to recognise your account. Never enter the full UAN; OpenFinance has no use for it.")
        FormError(error)
        FormButtons("Save", {
            val paise = if (hasOpening) MoneyFormatter.parseNonNegativeRupeesToPaise(amount) else null
            if (hasOpening && paise == null) error = "Enter the balance, or switch it off."
            else {
                val account = (existing ?: PfAccountEntity()).copy(
                    establishmentName = employer.trim(), uanLastFour = digits.ifEmpty { stored }, openingBalancePaise = paise, openingBalanceDate = if (hasOpening) DateUtils.isoDay(date) else null
                )
                val errors = EpfEpsEngine.validatePfAccount(account)
                if (errors.isNotEmpty()) error = errors.joinToString(" ") else onSave(account)
            }
        }, onDismiss)
    }
}
