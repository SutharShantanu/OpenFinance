package com.example.ui.screens.planning

import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.BudgetPeriodType
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.GoalCategory
import com.example.data.local.entity.InterestRateType
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.domain.engine.installmentDate
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.SalaryCalculator
import com.example.domain.engine.VariablePayFrequency
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles

/**
 * Planning forms open full screen (M3: forms with keyboard input on compact screens), so a stray
 * swipe or scrim tap can't discard what was typed. Close (X) or back dismisses; Save lives in [content].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanningModalSheet(
    title: String,
    onDismiss: () -> Unit,
    scrollableContent: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)
    ) {
        // A dialog has its own window, so its status and navigation icons need the theme's contrast too.
        val view = androidx.compose.ui.platform.LocalView.current
        val lightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        androidx.compose.runtime.SideEffect {
            (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { window ->
                androidx.core.view.WindowCompat.getInsetsController(window, view).run {
                    isAppearanceLightStatusBars = lightSurface
                    isAppearanceLightNavigationBars = lightSurface
                }
            }
        }
        androidx.compose.material3.Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                androidx.compose.material3.TopAppBar(
                    title = { Text(title, style = com.example.ui.components.StitchTextStyles.headlineMd, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                    },
                    colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
                val baseModifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                Column(
                    modifier = if (scrollableContent) baseModifier.verticalScroll(rememberScrollState()) else baseModifier,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
internal fun SheetErrorText(errorMsg: String?, testTag: String = "sheet_error_text") {
    if (errorMsg != null) {
        Text(
            text = errorMsg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .semantics { liveRegion = LiveRegionMode.Assertive }
                .testTag(testTag)
        )
    }
}

@Composable
fun CreateBudgetSheet(
    monthKey: String,
    categories: List<CategoryEntity>,
    onSave: (BudgetEntity) -> Unit,
    onDismiss: () -> Unit,
    existing: BudgetEntity? = null
) {
    val expenseCats = remember(categories) { categories.filter { it.type == "EXPENSE" } }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var limitText by remember { mutableStateOf(existing?.let { MoneyFormatter.paiseToEditableString(it.limitPaise) }.orEmpty()) }
    var selectedCatId by remember { mutableStateOf(if (existing != null) existing.categoryId else expenseCats.firstOrNull()?.id) }
    var period by remember { mutableStateOf(BudgetPeriodType.entries.firstOrNull { it.name == existing?.periodType } ?: BudgetPeriodType.MONTHLY) }
    var rollover by remember { mutableStateOf(existing?.rolloverEnabled ?: false) }
    var alert50 by remember { mutableStateOf(existing?.alert50 ?: true) }
    var alert75 by remember { mutableStateOf(existing?.alert75 ?: true) }
    var alert90 by remember { mutableStateOf(existing?.alert90 ?: true) }
    var alert100 by remember { mutableStateOf(existing?.alert100 ?: true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    PlanningModalSheet(title = if (existing != null) "Edit budget" else "Create budget", onDismiss = onDismiss) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; errorMsg = null },
            label = { Text("Budget title (e.g. Dining)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = limitText,
            onValueChange = { limitText = it; errorMsg = null },
            label = { Text("Limit (INR)") },
            prefix = { Text("₹ ") },
            isError = errorMsg != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Period", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BudgetPeriodType.entries.forEach { p ->
                FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
            }
        }
        Text("Category (or overall)", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedCatId == null,
                onClick = { selectedCatId = null },
                label = { Text("All expenses") }
            )
            expenseCats.forEach { c ->
                FilterChip(
                    selected = selectedCatId == c.id,
                    onClick = { selectedCatId = c.id; if (name.isBlank()) name = c.name },
                    label = { Text(c.name) }
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = rollover,
                    role = Role.Switch,
                    onValueChange = { rollover = it }
                )
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Rollover unspent balance", modifier = Modifier.weight(1f))
            Switch(checked = rollover, onCheckedChange = null)
        }
        Text("Alert thresholds", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = alert50, onClick = { alert50 = !alert50 }, label = { Text("50%") })
            FilterChip(selected = alert75, onClick = { alert75 = !alert75 }, label = { Text("75%") })
            FilterChip(selected = alert90, onClick = { alert90 = !alert90 }, label = { Text("90%") })
            FilterChip(selected = alert100, onClick = { alert100 = !alert100 }, label = { Text("100%") })
        }
        SheetErrorText(errorMsg)
        Button(
            onClick = {
                val paise = MoneyFormatter.parsePositiveRupeesToPaise(limitText)
                if (paise == null) {
                    errorMsg = "Enter a valid positive budget limit in INR."
                    return@Button
                }
                onSave(
                    (existing ?: BudgetEntity(name = "", monthKey = monthKey, limitPaise = paise)).copy(
                        name = name.trim().ifBlank { "Monthly Budget" },
                        categoryId = selectedCatId,
                        periodType = period.name,
                        limitPaise = paise,
                        rolloverEnabled = rollover,
                        alert50 = alert50,
                        alert75 = alert75,
                        alert90 = alert90,
                        alert100 = alert100
                    )
                )
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) { Text("Save budget") }
    }
}

@Composable
fun CreateCreditCardSheet(
    onSave: (CreditCardEntity) -> Unit,
    onDismiss: () -> Unit,
    existing: CreditCardEntity? = null
) {
    var bankName by remember { mutableStateOf(existing?.bankName.orEmpty()) }
    var nickname by remember { mutableStateOf(existing?.nickname.orEmpty()) }
    var last4 by remember { mutableStateOf(existing?.lastFourDigits.orEmpty()) }
    var limitText by remember { mutableStateOf(existing?.creditLimitPaise?.takeIf { it > 0L }?.let(MoneyFormatter::paiseToEditableString).orEmpty()) }
    var statementText by remember { mutableStateOf("") }
    var billingDay by remember { mutableStateOf("${existing?.billingDayOfMonth ?: 15}") }
    var dueDay by remember { mutableStateOf("${existing?.dueDayOfMonth ?: 5}") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    PlanningModalSheet(title = if (existing != null) "Edit credit card" else "Add credit card", onDismiss = onDismiss) {
        Text(
            "Only last 4 digits are stored. Never enter full card numbers or CVVs.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = bankName,
            onValueChange = { bankName = it; errorMsg = null },
            label = { Text("Bank name") },
            isError = errorMsg != null && bankName.isBlank(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = nickname,
            onValueChange = { nickname = it },
            label = { Text("Card nickname (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = last4,
            onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) { last4 = it; errorMsg = null } },
            label = { Text("Last 4 digits") },
            isError = errorMsg != null && last4.length != 4,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = limitText,
            onValueChange = { limitText = it; errorMsg = null },
            label = { Text("Credit limit (INR)") },
            prefix = { Text("₹ ") },
            isError = errorMsg != null && MoneyFormatter.parsePositiveRupeesToPaise(limitText) == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        // Statement amounts come from bills once a card exists, so editing leaves them alone.
        if (existing == null) OutlinedTextField(
            value = statementText,
            onValueChange = { statementText = it; errorMsg = null },
            label = { Text("Current statement balance (optional)") },
            prefix = { Text("₹ ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = billingDay,
                onValueChange = { if (it.length <= 2) billingDay = it.filter(Char::isDigit); errorMsg = null },
                label = { Text("Billing day (1-28)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = dueDay,
                onValueChange = { if (it.length <= 2) dueDay = it.filter(Char::isDigit); errorMsg = null },
                label = { Text("Due day (1-28)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }
        SheetErrorText(errorMsg)
        Button(
            onClick = {
                if (bankName.isBlank()) {
                    errorMsg = "Enter the issuing bank name."
                    return@Button
                }
                if (last4.length != 4) {
                    errorMsg = "Enter exactly 4 digits for the card identifier."
                    return@Button
                }
                val limit = MoneyFormatter.parsePositiveRupeesToPaise(limitText)
                if (limit == null) {
                    errorMsg = "Enter a valid positive credit limit in INR."
                    return@Button
                }
                val stmt = if (statementText.isBlank()) 0L else MoneyFormatter.parseNonNegativeRupeesToPaise(statementText)
                if (stmt == null) {
                    errorMsg = "Enter a valid non-negative statement balance."
                    return@Button
                }
                val bill = billingDay.toIntOrNull()
                val due = dueDay.toIntOrNull()
                // Banks may bill on 29–31; keep such a day when it was already on the card.
                fun allowed(day: Int?, current: Int?) = day != null && (day in 1..28 || day == current)
                if (bill == null || due == null || !allowed(bill, existing?.billingDayOfMonth) || !allowed(due, existing?.dueDayOfMonth)) {
                    errorMsg = "Billing and due days must be between 1 and 28."
                    return@Button
                }
                if (existing != null) {
                    onSave(
                        existing.copy(
                            bankName = bankName.trim(),
                            nickname = nickname.trim().ifBlank { bankName.trim() },
                            lastFourDigits = last4,
                            creditLimitPaise = limit,
                            billingDayOfMonth = bill,
                            dueDayOfMonth = due
                        )
                    )
                    return@Button
                }
                onSave(
                    CreditCardEntity(
                        bankName = bankName.trim(),
                        nickname = nickname.trim().ifBlank { bankName.trim() },
                        lastFourDigits = last4,
                        creditLimitPaise = limit,
                        billingDayOfMonth = bill,
                        dueDayOfMonth = due,
                        statementBalancePaise = stmt,
                        minimumDuePaise = (stmt / 20L)
                    )
                )
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) { Text("Save card") }
    }
}

@Composable
fun PayCardBillSheet(
    card: CreditCardEntity,
    outstandingPaise: Long,
    accounts: List<AccountEntity>,
    onPay: (String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember { mutableStateOf(MoneyFormatter.paiseToEditableString(outstandingPaise)) }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    PlanningModalSheet(title = "Pay bill: ${card.nickname}", onDismiss = onDismiss) {
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it; errorMsg = null },
            label = { Text("Payment amount (INR)") },
            prefix = { Text("₹ ") },
            isError = errorMsg != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Pay from account", style = MaterialTheme.typography.labelLarge)
        if (accounts.isEmpty()) {
            Text(
                "Add a bank or wallet account in Settings before recording a card bill settlement.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                accounts.forEach { acct ->
                    FilterChip(
                        selected = selectedAccountId == acct.id,
                        onClick = { selectedAccountId = acct.id; errorMsg = null },
                        label = { Text(acct.name) }
                    )
                }
            }
        }
        SheetErrorText(errorMsg)
        Button(
            onClick = {
                val acct = selectedAccountId
                if (acct == null) {
                    errorMsg = "Select a source account first."
                    return@Button
                }
                val paise = MoneyFormatter.parsePositiveRupeesToPaise(amountText)
                if (paise == null) {
                    errorMsg = "Enter a valid positive payment amount."
                    return@Button
                }
                onPay(acct, paise)
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) { Text("Record bill payment") }
    }
}

@Composable
fun CreateLoanSheet(
    accounts: List<AccountEntity>,
    onSave: (LoanEntity) -> Unit,
    onDismiss: () -> Unit,
    /** Pre-fill from an EMI the app already tracks (name, monthly amount, day). */
    prefillName: String = "",
    prefillEmiPaise: Long? = null,
    prefillDay: Int? = null,
    existing: LoanEntity? = null
) {
    var name by remember { mutableStateOf(existing?.name ?: prefillName) }
    var lender by remember { mutableStateOf(existing?.lender.orEmpty()) }
    var principalText by remember { mutableStateOf(existing?.originalPrincipalPaise?.let(MoneyFormatter::paiseToEditableString).orEmpty()) }
    var emiText by remember { mutableStateOf((existing?.emiAmountPaise ?: prefillEmiPaise)?.let(MoneyFormatter::paiseToEditableString).orEmpty()) }
    var rateText by remember { mutableStateOf(existing?.let { (it.interestRateBps / 100.0).toString() } ?: if (prefillEmiPaise != null) "" else "9.5") }
    var tenureText by remember { mutableStateOf(existing?.tenureMonths?.toString() ?: if (prefillEmiPaise != null) "" else "36") }
    var paidText by remember { mutableStateOf((existing?.paidInstallments ?: 0).toString()) }
    var dueDayText by remember { mutableStateOf((existing?.paymentDayOfMonth ?: prefillDay ?: 5).toString()) }
    var firstMonth by remember { mutableStateOf(DateUtils.monthKeyFromMillis(existing?.startDateMillis ?: System.currentTimeMillis())) }
    var verifiedText by remember { mutableStateOf(existing?.verifiedOutstandingPaise?.let(MoneyFormatter::paiseToEditableString).orEmpty()) }
    var loanType by remember { mutableStateOf(LoanType.entries.firstOrNull { it.name == existing?.loanType } ?: LoanType.PERSONAL) }
    var rateType by remember { mutableStateOf(InterestRateType.entries.firstOrNull { it.name == existing?.rateType } ?: InterestRateType.FIXED) }
    var linkedAcctId by remember { mutableStateOf(existing?.linkedAccountId) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    PlanningModalSheet(title = if (existing == null) "Add loan / EMI" else "Edit loan details", onDismiss = onDismiss) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; errorMsg = null },
            label = { Text("Loan name") },
            isError = errorMsg != null && name.isBlank(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = lender,
            onValueChange = { lender = it },
            label = { Text("Lender / bank") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LoanType.entries.forEach { t ->
                FilterChip(selected = loanType == t, onClick = { loanType = t }, label = { Text(t.label) })
            }
        }
        OutlinedTextField(
            value = principalText,
            onValueChange = { principalText = it; errorMsg = null },
            label = { Text("Original principal (INR)") },
            prefix = { Text("₹ ") },
            isError = errorMsg != null && MoneyFormatter.parsePositiveRupeesToPaise(principalText) == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = emiText,
            onValueChange = { emiText = it; errorMsg = null },
            label = { Text("Monthly EMI (optional)") },
            supportingText = { Text("With the EMI, the interest rate can be left blank: it's worked out for you.") },
            prefix = { Text("₹ ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = rateText,
                onValueChange = { rateText = it; errorMsg = null },
                label = { Text("Rate (% p.a.)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = tenureText,
                onValueChange = { tenureText = it.filter(Char::isDigit); errorMsg = null },
                label = { Text("Tenure (mo)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }
        OutlinedTextField(
            value = firstMonth,
            onValueChange = { firstMonth = it; errorMsg = null },
            label = { Text("First EMI month") },
            placeholder = { Text("YYYY-MM") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = paidText,
            onValueChange = { paidText = it.filter(Char::isDigit); errorMsg = null },
            label = { Text("EMIs already paid") },
            supportingText = { Text("Count the EMIs paid before this loan was added, so tracking starts at the right place.") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        // Day of the month the EMI is debited: a dial, since it's a value you turn to rather than type.
        com.example.ui.components.RotaryDial(
            value = dueDayText.toIntOrNull()?.coerceIn(1, 31) ?: 5,
            onValueChange = { dueDayText = it.toString(); errorMsg = null },
            range = 1..31,
            label = "EMI day of the month",
            format = { d -> d.toString() + when { d in 11..13 -> "th"; d % 10 == 1 -> "st"; d % 10 == 2 -> "nd"; d % 10 == 3 -> "rd"; else -> "th" } }
        )
        OutlinedTextField(
            value = verifiedText,
            onValueChange = { verifiedText = it; errorMsg = null },
            label = { Text("Lender verified balance (optional)") },
            prefix = { Text("₹ ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InterestRateType.entries.forEach { r ->
                FilterChip(selected = rateType == r, onClick = { rateType = r }, label = { Text(r.label) })
            }
        }
        if (accounts.isNotEmpty()) {
            Text("Linked debit account", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = linkedAcctId == null,
                    onClick = { linkedAcctId = null },
                    label = { Text("Unlinked") }
                )
                accounts.forEach { acct ->
                    FilterChip(
                        selected = linkedAcctId == acct.id,
                        onClick = { linkedAcctId = acct.id },
                        label = { Text(acct.name) }
                    )
                }
            }
        }
        SheetErrorText(errorMsg)
        Button(
            onClick = {
                if (name.isBlank()) {
                    errorMsg = "Enter a loan name."
                    return@Button
                }
                val principal = MoneyFormatter.parsePositiveRupeesToPaise(principalText)
                if (principal == null) {
                    errorMsg = "Enter a valid positive principal amount."
                    return@Button
                }
                val emiGiven = if (emiText.isBlank()) null else MoneyFormatter.parsePositiveRupeesToPaise(emiText) ?: run {
                    errorMsg = "Enter a valid monthly EMI."
                    return@Button
                }
                val rateVal = rateText.toDoubleOrNull()
                if ((rateVal == null && emiGiven == null) || (rateVal != null && (rateVal < 0.0 || rateVal > 60.0))) {
                    errorMsg = "Enter a valid annual interest rate (0–60%), or the monthly EMI."
                    return@Button
                }
                val tenure = tenureText.toIntOrNull()
                if (tenure == null || tenure !in 1..1200 || tenure < (existing?.installmentPayments?.keys?.maxOrNull() ?: 0)) {
                    errorMsg = "Enter 1–1,200 months and include every linked installment."
                    return@Button
                }
                val paid = paidText.toIntOrNull() ?: 0
                if (paid !in 0..tenure) {
                    errorMsg = "EMIs already paid must be between 0 and the tenure."
                    return@Button
                }
                val linkedThrough = existing?.installmentPayments?.keys?.maxOrNull() ?: 0
                if (paid < linkedThrough) {
                    errorMsg = "EMIs already paid can't be below linked installment $linkedThrough."
                    return@Button
                }
                if (!Regex("""[1-9][0-9]{3}-(0[1-9]|1[0-2])""").matches(firstMonth)) {
                    errorMsg = "Enter the first EMI month as YYYY-MM."
                    return@Button
                }
                val dueDay = dueDayText.toIntOrNull()
                if (dueDay == null || dueDay !in 1..31) {
                    errorMsg = "Choose the EMI due day."
                    return@Button
                }
                val start = java.util.Calendar.getInstance().apply {
                    timeInMillis = DateUtils.monthBounds(firstMonth).first
                    set(java.util.Calendar.DAY_OF_MONTH, dueDay.coerceAtMost(getActualMaximum(java.util.Calendar.DAY_OF_MONTH)))
                }.timeInMillis
                val verified = if (verifiedText.isBlank()) {
                    null
                } else {
                    MoneyFormatter.parseNonNegativeRupeesToPaise(verifiedText) ?: run {
                        errorMsg = "Enter a valid non-negative verified balance."
                        return@Button
                    }
                }
                val rateBps = rateVal?.let { (it * 100.0).toInt() }
                    ?: emiGiven?.let { impliedRateBps(principal, it, tenure) }
                    ?: 0
                val emi = emiGiven ?: LoanEmiCalculator.calculateMonthlyEmiPaise(principal, rateBps, tenure)
                onSave(
                    LoanEntity(
                        id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        revision = existing?.revision ?: 0,
                        isDemoData = existing?.isDemoData ?: false,
                        verifiedAsOfMillis = existing?.verifiedAsOfMillis?.takeIf { existing.verifiedOutstandingPaise == verified },
                        name = name.trim(),
                        lender = lender.trim().ifBlank { "Bank" },
                        loanType = loanType.name,
                        originalPrincipalPaise = principal,
                        verifiedOutstandingPaise = verified,
                        interestRateBps = rateBps,
                        rateType = rateType.name,
                        emiAmountPaise = emi,
                        startDateMillis = start,
                        tenureMonths = tenure,
                        paidInstallments = paid,
                        paymentDayOfMonth = dueDay,
                        linkedAccountId = linkedAcctId
                    )
                )
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) { Text("Save loan") }
    }
}

@Composable
fun LoanScheduleAndPrepaySheet(
    loan: LoanEntity,
    masked: Boolean,
    onDismiss: () -> Unit
) {
    val schedule = remember(loan) { LoanEmiCalculator.generateSchedule(loan) }
    var extraMonthlyText by remember { mutableStateOf("2000") }
    var lumpSumText by remember { mutableStateOf("25000") }
    val parsedExtra = if (extraMonthlyText.isBlank()) 0L else MoneyFormatter.parseNonNegativeRupeesToPaise(extraMonthlyText)
    val parsedLump = if (lumpSumText.isBlank()) 0L else MoneyFormatter.parseNonNegativeRupeesToPaise(lumpSumText)
    val simResult = remember(loan, parsedExtra, parsedLump) {
        LoanEmiCalculator.simulateEarlyRepayment(
            loan = loan,
            extraMonthlyPaise = parsedExtra ?: 0L,
            lumpSumPrepaymentPaise = parsedLump ?: 0L
        )
    }

    PlanningModalSheet(
        title = "${loan.name} — Schedule & Prepay",
        onDismiss = onDismiss,
        scrollableContent = false
    ) {
        Text("Early repayment calculator", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = extraMonthlyText,
                onValueChange = { extraMonthlyText = it },
                label = { Text("Extra/mo ₹") },
                isError = parsedExtra == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = lumpSumText,
                onValueChange = { lumpSumText = it },
                label = { Text("Lump sum ₹") },
                isError = parsedLump == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }
        if (parsedExtra == null || parsedLump == null) {
            SheetErrorText("Enter valid non-negative prepayment amounts.")
        } else {
            Text(
                text = if (masked) "Saves ${simResult.monthsSaved} months"
                else "Saves ${simResult.monthsSaved} months & ${MoneyFormatter.formatPaise(simResult.interestSavedPaise)} interest • Done ${DateUtils.formatShortMonth(DateUtils.monthKeyFromMillis(simResult.newCompletionDateMillis))}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        HorizontalDivider()
        Text("Amortization schedule (${schedule.size} EMIs)", style = MaterialTheme.typography.titleSmall)
        LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
            items(schedule, key = { it.installmentNumber }) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "#${row.installmentNumber} ${if (row.isPaid) "✓" else ""}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        if (masked) "P: •• | I: ••"
                        else "P: ${MoneyFormatter.formatCompactPaise(row.principalComponentPaise)} | I: ${MoneyFormatter.formatCompactPaise(row.interestComponentPaise)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = onDismiss,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) { Text("Done") }
    }
}

@Composable
fun CreateSalarySheet(
    previousCtcPaise: Long?,
    initialRecord: SalaryRecordEntity? = null,
    onSave: (SalaryRecordEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val initialFixedPct = remember(initialRecord) {
        if (initialRecord != null && initialRecord.annualCtcPaise > 0L) {
            ((initialRecord.fixedCompensationPaise * 100.0) / initialRecord.annualCtcPaise).toInt().coerceIn(0, 100)
        } else 90
    }
    var fromAnnualCtc by remember { mutableStateOf(true) }
    var employer by remember { mutableStateOf(initialRecord?.employerName.orEmpty()) }
    var designation by remember { mutableStateOf(initialRecord?.designation.orEmpty()) }
    var ctcText by remember {
        mutableStateOf(
            initialRecord?.annualCtcPaise?.let { MoneyFormatter.paiseToEditableString(it) }.orEmpty()
        )
    }
    var fixedPctText by remember { mutableStateOf(initialFixedPct.toString()) }
    var variableFrequency by remember {
        mutableStateOf(
            when {
                initialRecord?.notes?.contains("Annual", true) == true -> VariablePayFrequency.ANNUAL
                initialRecord?.notes?.contains("Monthly", true) == true -> VariablePayFrequency.MONTHLY
                else -> VariablePayFrequency.QUARTERLY
            }
        )
    }
    var grossText by remember {
        mutableStateOf(initialRecord?.monthlyGrossPaise?.let { MoneyFormatter.paiseToEditableString(it) }.orEmpty())
    }
    var inHandOverrideText by remember {
        mutableStateOf(initialRecord?.actualInHandPaise?.let { MoneyFormatter.paiseToEditableString(it) }.orEmpty())
    }
    var variableAnnualText by remember {
        mutableStateOf(initialRecord?.variableCompensationPaise?.let { MoneyFormatter.paiseToEditableString(it) } ?: "0")
    }
    var employeeEpfText by remember {
        mutableStateOf(
            MoneyFormatter.paiseToEditableString(
                initialRecord?.let { if (it.employeeEpfPaise > 0L) it.employeeEpfPaise else it.pfContributionPaise } ?: 0L
            )
        )
    }
    var employerEpfText by remember {
        mutableStateOf(MoneyFormatter.paiseToEditableString(initialRecord?.employerEpfPaise ?: 0L))
    }
    var epsText by remember {
        mutableStateOf(MoneyFormatter.paiseToEditableString(initialRecord?.epsPaise ?: 0L))
    }
    var deductionsText by remember {
        mutableStateOf(initialRecord?.deductionsPaise?.let { MoneyFormatter.paiseToEditableString(it) } ?: "0")
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedCtc = MoneyFormatter.parsePositiveRupeesToPaise(ctcText)
    val parsedFixedPct = fixedPctText.trim().toIntOrNull()?.coerceIn(0, 100)
    val parsedEmployeeEpf = SalaryCalculator.parseSumExpressionRupeesToPaise(employeeEpfText)
    val parsedEmployerEpf = SalaryCalculator.parseSumExpressionRupeesToPaise(employerEpfText)
    val parsedEps = SalaryCalculator.parseSumExpressionRupeesToPaise(epsText)
    val parsedPf = parsedEmployeeEpf
    val parsedDed = SalaryCalculator.parseSumExpressionRupeesToPaise(deductionsText)
    val ctcPreview = if (fromAnnualCtc && parsedCtc != null && parsedFixedPct != null) {
        SalaryCalculator.calculateFromAnnualCtc(
            annualCtcPaise = parsedCtc,
            fixedPercent = parsedFixedPct,
            monthlyPfPaise = parsedPf ?: 0L,
            monthlyOtherDeductionsPaise = parsedDed ?: 0L,
            variableFrequency = variableFrequency
        )
    } else null

    PlanningModalSheet(
        title = if (initialRecord == null) "Add Salary Record" else "Edit Salary Record",
        onDismiss = onDismiss
    ) {
        ExpressiveConnectedButtonGroup(
            options = listOf(
                ConnectedGroupOption(true, "From Annual CTC"),
                ConnectedGroupOption(false, "Monthly Gross")
            ),
            selected = fromAnnualCtc,
            onSelect = { fromAnnualCtc = it; errorMsg = null }
        )
        OutlinedTextField(
            value = employer,
            onValueChange = { employer = it; errorMsg = null },
            label = { Text("Employer") },
            isError = errorMsg != null && employer.isBlank(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = designation,
            onValueChange = { designation = it },
            label = { Text("Designation") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (fromAnnualCtc) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ctcText,
                    onValueChange = { ctcText = it; errorMsg = null },
                    label = { Text("Annual CTC (INR)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1.4f)
                )
                OutlinedTextField(
                    value = fixedPctText,
                    onValueChange = { fixedPctText = it; errorMsg = null },
                    label = { Text("Fixed %") },
                    suffix = { Text("%") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.8f)
                )
            }
            Text("VARIABLE PAYOUT SCHEDULE (${100 - (parsedFixedPct ?: 90)}%)", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VariablePayFrequency.entries.forEach { freq ->
                    FilterChip(
                        selected = variableFrequency == freq,
                        onClick = { variableFrequency = freq },
                        label = { Text(freq.label) },
                        shape = CircleShape
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = grossText,
                onValueChange = { grossText = it; errorMsg = null },
                label = { Text("Monthly gross (INR)") },
                prefix = { Text("₹ ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = variableAnnualText,
                onValueChange = { variableAnnualText = it; errorMsg = null },
                label = { Text("Annual variable pay (INR)") },
                prefix = { Text("₹ ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text("STATUTORY RETIREMENT (SEPARATE BUCKETS)", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = employeeEpfText,
                onValueChange = { employeeEpfText = it; errorMsg = null },
                label = { Text("Employee EPF / mo") },
                prefix = { Text("₹ ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                isError = parsedEmployeeEpf == null,
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = employerEpfText,
                onValueChange = { employerEpfText = it; errorMsg = null },
                label = { Text("Employer EPF / mo") },
                prefix = { Text("₹ ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                isError = parsedEmployerEpf == null,
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = epsText,
                onValueChange = { epsText = it; errorMsg = null },
                label = { Text("EPS (Pension) / mo") },
                prefix = { Text("₹ ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                isError = parsedEps == null,
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = deductionsText,
                onValueChange = { deductionsText = it; errorMsg = null },
                label = { Text("Tax / ded / mo") },
                prefix = { Text("₹ ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                isError = parsedDed == null,
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }
        if (ctcPreview != null) {
            Surface(
                shape = ExpressiveShapes.CardCompact,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "MONTHLY BREAKDOWN (${ctcPreview.fixedPercent}% FIXED ÷ 12)",
                        style = ExpressiveTextStyles.eyebrow,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        "Fixed gross: ${MoneyFormatter.formatPaise(ctcPreview.monthlyFixedGrossPaise)}/mo · Est. in-hand: ${MoneyFormatter.formatPaise(ctcPreview.estimatedMonthlyInHandPaise)}/mo",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    if (ctcPreview.annualVariablePaise > 0L) {
                        Text(
                            "Variable (${100 - ctcPreview.fixedPercent}% ${ctcPreview.variableFrequency.label.lowercase()}): ${MoneyFormatter.formatPaise(ctcPreview.periodicVariablePaise)} (${MoneyFormatter.formatPaise(ctcPreview.annualVariablePaise)}/yr)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = inHandOverrideText,
            onValueChange = { inHandOverrideText = it; errorMsg = null },
            label = {
                Text(
                    if (ctcPreview != null) "Monthly In-Hand Override (Optional)" else "Actual Monthly In-Hand (INR)"
                )
            },
            placeholder = {
                ctcPreview?.let { Text(MoneyFormatter.paiseToEditableString(it.estimatedMonthlyInHandPaise)) }
            },
            prefix = { Text("₹ ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        SheetErrorText(errorMsg)
        Button(
            onClick = {
                if (employer.isBlank()) {
                    errorMsg = "Enter your employer name."
                    return@Button
                }
                val employeeEpf = SalaryCalculator.parseSumExpressionRupeesToPaise(employeeEpfText)
                val employerEpf = SalaryCalculator.parseSumExpressionRupeesToPaise(employerEpfText)
                val eps = SalaryCalculator.parseSumExpressionRupeesToPaise(epsText)
                val ded = SalaryCalculator.parseSumExpressionRupeesToPaise(deductionsText)
                if (employeeEpf == null || employerEpf == null || eps == null || ded == null) {
                    errorMsg = "Employee EPF, Employer EPF, EPS, and Tax/Deductions must be valid non-negative amounts."
                    return@Button
                }
                val pf = employeeEpf
                val gross: Long
                val fixedAnnual: Long
                val variable: Long
                val ctc: Long
                val resolvedInHand: Long
                val structureNote: String
                if (fromAnnualCtc) {
                    val annualCtc = MoneyFormatter.parsePositiveRupeesToPaise(ctcText)
                    val pct = fixedPctText.trim().toIntOrNull()
                    if (annualCtc == null) {
                        errorMsg = "Enter a valid positive annual CTC in INR."
                        return@Button
                    }
                    if (pct == null || pct !in 1..100) {
                        errorMsg = "Fixed pay % must be between 1 and 100."
                        return@Button
                    }
                    val computed = SalaryCalculator.calculateFromAnnualCtc(
                        annualCtcPaise = annualCtc,
                        fixedPercent = pct,
                        monthlyPfPaise = pf,
                        monthlyOtherDeductionsPaise = ded,
                        variableFrequency = variableFrequency
                    )
                    gross = computed.monthlyFixedGrossPaise
                    fixedAnnual = computed.annualFixedPaise
                    variable = computed.annualVariablePaise
                    ctc = computed.annualCtcPaise
                    resolvedInHand = if (inHandOverrideText.isBlank()) {
                        computed.estimatedMonthlyInHandPaise
                    } else {
                        MoneyFormatter.parsePositiveRupeesToPaise(inHandOverrideText) ?: run {
                            errorMsg = "Enter a valid positive monthly in-hand amount."
                            return@Button
                        }
                    }
                    structureNote = "${pct}% fixed ÷ 12 · ${100 - pct}% ${variableFrequency.label.lowercase()} variable"
                } else {
                    val directGross = MoneyFormatter.parsePositiveRupeesToPaise(grossText)
                    if (directGross == null) {
                        errorMsg = "Enter a valid positive monthly gross salary."
                        return@Button
                    }
                    val directVar = MoneyFormatter.parseNonNegativeRupeesToPaise(variableAnnualText.ifBlank { "0" })
                    if (directVar == null) {
                        errorMsg = "Variable pay must be a valid non-negative amount."
                        return@Button
                    }
                    gross = directGross
                    fixedAnnual = directGross * 12L
                    variable = directVar
                    ctc = fixedAnnual + directVar
                    resolvedInHand = if (inHandOverrideText.isBlank()) {
                        SalaryCalculator.calculateEstimatedMonthlyInHandPaise(directGross, ded, pf)
                    } else {
                        MoneyFormatter.parsePositiveRupeesToPaise(inHandOverrideText) ?: run {
                            errorMsg = "Enter a valid positive monthly in-hand amount."
                            return@Button
                        }
                    }
                    structureNote = initialRecord?.notes.orEmpty()
                }
                val incBps = if (initialRecord == null && previousCtcPaise != null && previousCtcPaise > 0L) {
                    SalaryCalculator.calculateIncrementPercentBps(previousCtcPaise, ctc)
                } else {
                    initialRecord?.incrementPercentBps ?: 0
                }
                val record = (initialRecord ?: SalaryRecordEntity(
                    employerName = employer.trim(),
                    designation = designation.trim().ifBlank { "Employee" },
                    effectiveDateMillis = System.currentTimeMillis(),
                    monthlyGrossPaise = gross,
                    fixedCompensationPaise = fixedAnnual,
                    variableCompensationPaise = variable,
                    annualCtcPaise = ctc,
                    actualInHandPaise = resolvedInHand,
                    deductionsPaise = ded,
                    pfContributionPaise = pf,
                    employeeEpfPaise = employeeEpf,
                    employerEpfPaise = employerEpf,
                    epsPaise = eps
                )).copy(
                    employerName = employer.trim(),
                    designation = designation.trim().ifBlank { "Employee" },
                    monthlyGrossPaise = gross,
                    fixedCompensationPaise = fixedAnnual,
                    variableCompensationPaise = variable,
                    annualCtcPaise = ctc,
                    actualInHandPaise = resolvedInHand,
                    deductionsPaise = ded,
                    pfContributionPaise = pf,
                    employeeEpfPaise = employeeEpf,
                    employerEpfPaise = employerEpf,
                    epsPaise = eps,
                    incrementPercentBps = incBps,
                    notes = structureNote
                )
                val validation = com.example.domain.engine.LedgerValidator.validateSalaryRecord(record)
                if (validation is com.example.domain.engine.LedgerValidationResult.Invalid) {
                    errorMsg = validation.message
                    return@Button
                }
                onSave(record)
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) { Text(if (initialRecord == null) "Save Salary Record" else "Update Salary Record") }
    }
}

@Composable
fun CreateGoalSheet(
    onSave: (SavingsGoalEntity) -> Unit,
    onDismiss: () -> Unit,
    existing: SavingsGoalEntity? = null
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var targetText by remember { mutableStateOf(existing?.let { MoneyFormatter.paiseToEditableString(it.targetAmountPaise) }.orEmpty()) }
    val initialMonths = remember {
        existing?.let { com.example.domain.engine.SavingsGoalsEngine.evaluateGoal(it).monthsRemaining.toString() } ?: "12"
    }
    var monthsText by remember { mutableStateOf(initialMonths) }
    var category by remember { mutableStateOf(GoalCategory.entries.firstOrNull { it.name == existing?.category } ?: GoalCategory.GENERAL) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    PlanningModalSheet(title = if (existing != null) "Edit goal" else "Create savings goal", onDismiss = onDismiss) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; errorMsg = null },
            label = { Text("Goal name") },
            isError = errorMsg != null && name.isBlank(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = targetText,
            onValueChange = { targetText = it; errorMsg = null },
            label = { Text("Target amount (INR)") },
            prefix = { Text("₹ ") },
            isError = errorMsg != null && MoneyFormatter.parsePositiveRupeesToPaise(targetText) == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = monthsText,
            onValueChange = { monthsText = it.filter(Char::isDigit); errorMsg = null },
            label = { Text("Target months from now") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GoalCategory.entries.forEach { c ->
                FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.label) })
            }
        }
        SheetErrorText(errorMsg)
        Button(
            onClick = {
                if (name.isBlank()) {
                    errorMsg = "Enter a goal name."
                    return@Button
                }
                val target = MoneyFormatter.parsePositiveRupeesToPaise(targetText)
                if (target == null) {
                    errorMsg = "Enter a valid positive target amount."
                    return@Button
                }
                val months = monthsText.toIntOrNull()
                val keepDate = existing != null && monthsText == initialMonths
                if (!keepDate && (months == null || months < 1)) {
                    errorMsg = "Target horizon must be at least 1 month."
                    return@Button
                }
                val deadline = if (keepDate) existing!!.deadlineMillis else DateUtils.addMonths(System.currentTimeMillis(), months!!)
                onSave(
                    (existing ?: SavingsGoalEntity(name = "", targetAmountPaise = target, deadlineMillis = deadline))
                        .copy(name = name.trim(), category = category.name, deadlineMillis = deadline)
                        .withTarget(target)
                )
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) { Text(if (existing != null) "Save goal" else "Create goal") }
    }
}

@Composable
fun GoalContributionSheet(
    goal: SavingsGoalEntity,
    accounts: List<AccountEntity>,
    onContribute: (Long, String?, String) -> Unit,
    onDismiss: () -> Unit
) {
    var amtText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    PlanningModalSheet(title = "Contribute: ${goal.name}", onDismiss = onDismiss) {
        OutlinedTextField(
            value = amtText,
            onValueChange = { amtText = it; errorMsg = null },
            label = { Text("Amount (INR)") },
            prefix = { Text("₹ ") },
            isError = errorMsg != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (accounts.isNotEmpty()) {
            Text("Source account (optional)", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                accounts.forEach { acct ->
                    FilterChip(
                        selected = selectedAccountId == acct.id,
                        onClick = { selectedAccountId = acct.id },
                        label = { Text(acct.name) }
                    )
                }
            }
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        SheetErrorText(errorMsg)
        Button(
            onClick = {
                val paise = MoneyFormatter.parsePositiveRupeesToPaise(amtText)
                if (paise == null) {
                    errorMsg = "Enter a valid positive contribution amount."
                    return@Button
                }
                onContribute(paise, selectedAccountId, notes.trim())
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) { Text("Add contribution") }
    }
}

@Composable
fun CreateRecurringSheet(
    accounts: List<AccountEntity>,
    onSave: (RecurringPaymentEntity) -> Unit,
    onDismiss: () -> Unit,
    existing: RecurringPaymentEntity? = null
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var amountText by remember { mutableStateOf(existing?.let { MoneyFormatter.paiseToEditableString(it.amountPaise) }.orEmpty()) }
    val initialDay = existing?.let { DateUtils.dayOfMonth(it.nextDueDateMillis) }
    var dueDayText by remember { mutableStateOf("${initialDay ?: 10}") }
    var freq by remember { mutableStateOf(RecurrenceFrequency.entries.firstOrNull { it.name == existing?.frequency } ?: RecurrenceFrequency.MONTHLY) }
    var acctId by remember { mutableStateOf(if (existing != null) existing.accountId else accounts.firstOrNull()?.id) }
    var reminderDays by remember { mutableStateOf(existing?.reminderDaysBefore ?: 2) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    PlanningModalSheet(title = if (existing != null) "Edit bill" else "Add recurring payment", onDismiss = onDismiss) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it; errorMsg = null },
            label = { Text("Title (e.g. Rent, Broadband)") },
            isError = errorMsg != null && title.isBlank(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it; errorMsg = null },
            label = { Text("Expected amount (INR)") },
            prefix = { Text("₹ ") },
            isError = errorMsg != null && MoneyFormatter.parsePositiveRupeesToPaise(amountText) == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = dueDayText,
            onValueChange = { if (it.length <= 2) dueDayText = it.filter(Char::isDigit); errorMsg = null },
            label = { Text("Due day of month (1-28)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Frequency", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RecurrenceFrequency.entries.forEach { f ->
                FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(f.label) })
            }
        }
        if (accounts.isNotEmpty()) {
            Text("Pay from account", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                accounts.forEach { acct ->
                    FilterChip(
                        selected = acctId == acct.id,
                        onClick = { acctId = acct.id },
                        label = { Text(acct.name) }
                    )
                }
            }
        }
        Text("Remind me", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            (listOf(0, 1, 2, 3, 7) + reminderDays).distinct().sorted().forEach { d ->
                FilterChip(selected = reminderDays == d, onClick = { reminderDays = d }, label = { Text(reminderLabel(d)) })
            }
        }
        SheetErrorText(errorMsg)
        Button(
            onClick = {
                if (title.isBlank()) {
                    errorMsg = "Enter a title for this recurring bill."
                    return@Button
                }
                val amt = MoneyFormatter.parsePositiveRupeesToPaise(amountText)
                if (amt == null) {
                    errorMsg = "Enter a valid positive amount in INR."
                    return@Button
                }
                val day = dueDayText.toIntOrNull()
                if (day == null || (day !in 1..28 && day != initialDay)) {
                    errorMsg = "Due day must be between 1 and 28."
                    return@Button
                }
                onSave(
                    (existing ?: RecurringPaymentEntity(title = "", amountPaise = amt, nextDueDateMillis = DateUtils.nextOccurrenceForDayOfMonth(day))).let {
                        it.copy(
                            title = title.trim(),
                            amountPaise = amt,
                            frequency = freq.name,
                            nextDueDateMillis = it.nextDueDateMillis.withDayOfMonth(day),
                            accountId = acctId,
                            reminderDaysBefore = reminderDays,
                            isConfirmed = true
                        )
                    }
                )
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) { Text("Save recurring bill") }
    }
}

/** The same month and time on another day, so changing a yearly bill's day keeps its year. */
internal fun Long.withDayOfMonth(day: Int): Long = java.util.Calendar.getInstance().let {
    it.timeInMillis = this
    it.set(java.util.Calendar.DAY_OF_MONTH, day.coerceIn(1, it.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)))
    it.timeInMillis
}

/**
 * "Mark paid" always goes through here: the user picks the real money-out transaction that paid
 * the EMI / bill / card, so nothing is marked paid on faith and nothing is double counted.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun PickPaymentTransactionSheet(
    title: String,
    expectedPaise: Long,
    candidates: List<com.example.data.local.entity.TransactionEntity>,
    hideBalances: Boolean,
    loan: LoanEntity?,
    error: String?,
    onPick: (com.example.data.local.entity.TransactionEntity, Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val unmatched = remember(loan) { loan?.let { l -> (1..l.tenureMonths).filterNot(l::isInstallmentPaid) }.orEmpty() }
    var number by remember(loan?.id, unmatched) { mutableStateOf(unmatched.firstOrNull()) }
    var choosing by remember { mutableStateOf(false) }
    var selectedTxId by remember(title, candidates) { mutableStateOf<String?>(null) }
    val due = number?.let { loan?.installmentDate(it) }
    val sorted = remember(candidates, expectedPaise, due) {
        candidates.sortedWith(
            compareBy<com.example.data.local.entity.TransactionEntity> {
                it.type != com.example.data.local.entity.TransactionType.EXPENSE.name &&
                    it.type != com.example.data.local.entity.TransactionType.TRANSFER.name
            }
                .thenBy { kotlin.math.abs(it.amountPaise - expectedPaise) > 100L }
                .thenBy { if (due == null) 0L else kotlin.math.abs(it.timestampMillis - due) }
                .thenByDescending { it.timestampMillis }
        )
    }
    val selectedTx = remember(sorted, selectedTxId) { sorted.firstOrNull { it.id == selectedTxId } }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Which payment was this?", style = MaterialTheme.typography.titleLarge)
            Text(
                "$title · expected ${com.example.core.util.MoneyFormatter.formatPaise(expectedPaise, masked = hideBalances)}. " +
                    "Select any transaction (the amount paid can be more or less than expected).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (loan != null) {
                androidx.compose.foundation.layout.Box {
                    androidx.compose.material3.OutlinedButton(onClick = { choosing = true }, enabled = unmatched.isNotEmpty()) {
                        Text(number?.let { "EMI $it · ${DateUtils.formatShortDate(loan.installmentDate(it))}" } ?: "All installments linked")
                    }
                    androidx.compose.material3.DropdownMenu(choosing, { choosing = false }, modifier = Modifier.heightIn(max = 320.dp)) {
                        unmatched.forEach { n ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("EMI $n · ${DateUtils.formatShortDate(loan.installmentDate(n))}") },
                                onClick = { number = n; choosing = false }
                            )
                        }
                    }
                }
            }
            SheetErrorText(error)
            if (sorted.isEmpty()) {
                Text(
                    "No transactions available yet. Sync bank SMS or import your statement first.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(com.example.ui.theme.ListStyle.Segmented.gap)
                ) {
                    items(sorted.size, key = { sorted[it].id }) { i ->
                        val tx = sorted[i]
                        val match = kotlin.math.abs(tx.amountPaise - expectedPaise) <= 100L
                        val isSelected = tx.id == selectedTxId
                        val container = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }
                        val contentColor = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        val itemShape = androidx.compose.material3.ListItemDefaults.segmentedShapes(
                            index = i,
                            count = sorted.size
                        ).shape
                        val merchantLabel = tx.merchant.ifBlank { tx.description.ifBlank { "Transaction" } }
                        val meta = buildString {
                            append(com.example.core.util.DateUtils.formatShortDate(tx.timestampMillis))
                            if (match) append(" · amount matches")
                            if (!tx.paymentTarget.isNullOrBlank()) append(" · linked")
                        }
                        Surface(
                            onClick = { selectedTxId = tx.id },
                            shape = itemShape,
                            color = container,
                            contentColor = contentColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        merchantLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        com.example.core.util.MoneyFormatter.formatPaise(tx.amountPaise, masked = hideBalances),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                        fontFamily = com.example.ui.theme.MoneyFontFamily,
                                        softWrap = false,
                                        maxLines = 1,
                                        color = when {
                                            isSelected -> contentColor
                                            match -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    if (isSelected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        val picked = selectedTx ?: return@Button
                        if (loan == null || number != null) onPick(picked, number)
                    },
                    enabled = selectedTx != null && (loan == null || number != null),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                ) {
                    Text(
                        selectedTx?.let {
                            "Link ${com.example.core.util.MoneyFormatter.formatPaise(it.amountPaise, masked = hideBalances)}"
                        } ?: "Select a transaction"
                    )
                }
            }
        }
    }
}

private enum class HistoryKind { Due, Upcoming, Unmatched, Paid, Started }

/** One line of a loan's history. */
private data class LoanHistoryRow(
    val title: String, val detail: String, val millis: Long, val amountPaise: Long, val kind: HistoryKind, val split: String = "", val transactionId: String? = null
)

/**
 * A loan's history: a paid-so-far summary, then a timeline of the next EMI, the ones still to
 * come, every instalment paid (with the bank transaction that paid it when one is linked) and the
 * purchase or disbursal it started from.
 */
@Composable
fun LoanHistorySheet(
    loan: LoanEntity,
    transactions: List<com.example.data.local.entity.TransactionEntity>,
    cards: List<com.example.domain.engine.CreditCardSummary>,
    masked: Boolean,
    onUnlink: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val rows = androidx.compose.runtime.remember(loan, transactions, cards, masked) { loanHistory(loan, transactions, cards, masked) }
    fun money(p: Long) = if (masked) "••••" else MoneyFormatter.formatPaise(p)
    val left = (loan.tenureMonths - loan.paidInstallments).coerceAtLeast(0)
    val sections = listOf(
        "NEXT" to rows.filter { it.kind == HistoryKind.Due },
        "COMING UP" to rows.filter { it.kind == HistoryKind.Upcoming },
        "MISSING PAYMENT MATCH" to rows.filter { it.kind == HistoryKind.Unmatched },
        "PAID" to rows.filter { it.kind == HistoryKind.Paid },
        "HOW IT STARTED" to rows.filter { it.kind == HistoryKind.Started }
    ).filter { it.second.isNotEmpty() }

    PlanningModalSheet(title = loan.name, onDismiss = onDismiss, scrollableContent = false) {
        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(loan.lender, style = MaterialTheme.typography.labelLarge)
                        Text("PAID SO FAR", style = com.example.ui.theme.ExpressiveTextStyles.eyebrow)
                        Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                            Text(money(loan.paidAmountPaise), style = MaterialTheme.typography.headlineMedium, fontFamily = com.example.ui.theme.MoneyFontFamily)
                            Text(
                                "  of ${money(com.example.domain.engine.LoanEmiCalculator.generateSchedule(loan).sumOf { it.emiPaise }.takeIf { it > 0 } ?: (loan.emiAmountPaise * loan.tenureMonths))}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = com.example.ui.theme.MoneyFontFamily,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        com.example.ui.components.ExpressiveWavyProgressBar(
                            progress = loan.paidInstallments / loan.tenureMonths.coerceAtLeast(1).toFloat()
                        )
                        val schedule = androidx.compose.runtime.remember(loan) { com.example.domain.engine.LoanEmiCalculator.generateSchedule(loan) }
                        if (schedule.isNotEmpty()) Text(
                            "Principal ${money(loan.originalPrincipalPaise)} + interest ${money(schedule.sumOf { it.interestComponentPaise })}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = com.example.ui.theme.MoneyFontFamily
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SummaryChip("${loan.paidInstallments}/${loan.tenureMonths} paid")
                            SummaryChip(if (left == 0) "Closed" else "$left left")
                            SummaryChip("Ends ${java.text.SimpleDateFormat("MMM yyyy", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                                .format(java.util.Date(DateUtils.addMonths(loan.startDateMillis, loan.tenureMonths - 1)))}")
                        }
                    }
                }
            }
            sections.forEach { (header, list) ->
                item {
                    Text(
                        header,
                        style = com.example.ui.theme.ExpressiveTextStyles.eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                    )
                }
                items(
                    count = list.size,
                    key = { idx -> "${header}_${idx}_${list[idx].title}_${list[idx].millis}_${list[idx].transactionId.orEmpty()}" }
                ) { idx -> TimelineRow(list[idx], isLast = idx == list.lastIndex, amount = money(list[idx].amountPaise), onUnlink = onUnlink) }
            }
        }
    }
}

@Composable
private fun SummaryChip(text: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)) {
        Text(text, style = MaterialTheme.typography.labelMedium, fontFamily = com.example.ui.theme.MoneyFontFamily, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** Timeline entry: a status dot (with a line to the next entry) and the instalment's details. */
@Composable
private fun TimelineRow(r: LoanHistoryRow, isLast: Boolean, amount: String, onUnlink: (String) -> Unit) {
    val style: Triple<androidx.compose.ui.graphics.vector.ImageVector, androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> = when (r.kind) {
        HistoryKind.Paid -> Triple(androidx.compose.material.icons.Icons.Filled.Check, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
        HistoryKind.Unmatched, HistoryKind.Due -> Triple(androidx.compose.material.icons.Icons.Filled.Schedule, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary)
        HistoryKind.Upcoming -> Triple(androidx.compose.material.icons.Icons.Filled.Event, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
        HistoryKind.Started -> Triple(androidx.compose.material.icons.Icons.Filled.ShoppingBag, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.onSecondary)
    }
    val (icon, bg, fg) = style
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, modifier = Modifier.width(36.dp)) {
            Surface(shape = CircleShape, color = bg, contentColor = fg, modifier = Modifier.size(32.dp)) {
                androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
            if (!isLast) androidx.compose.foundation.layout.Box(
                Modifier.width(2.dp).weight(1f).background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
        Row(
            Modifier.weight(1f).padding(start = 12.dp, bottom = if (isLast) 0.dp else 16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.Top
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(r.title, style = MaterialTheme.typography.titleSmall)
                Text(DateUtils.formatShortDate(r.millis), style = MaterialTheme.typography.bodySmall, fontFamily = com.example.ui.theme.MoneyFontFamily, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (r.detail.isNotBlank()) Text(r.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                r.transactionId?.let { id -> androidx.compose.material3.TextButton(onClick = { onUnlink(id) }) { Text("Unlink payment") } }
                if (r.split.isNotBlank()) Text(r.split, style = MaterialTheme.typography.bodySmall, fontFamily = com.example.ui.theme.MoneyFontFamily, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(amount, style = MaterialTheme.typography.titleSmall, fontFamily = com.example.ui.theme.MoneyFontFamily)
        }
    }
}

private fun loanHistory(
    loan: LoanEntity,
    transactions: List<com.example.data.local.entity.TransactionEntity>,
    cards: List<com.example.domain.engine.CreditCardSummary>,
    masked: Boolean
): List<LoanHistoryRow> {
    val live = transactions.filter { !it.isDeleted }
    val schedule = com.example.domain.engine.LoanEmiCalculator.generateSchedule(loan)
    fun split(i: Int) = schedule.getOrNull(i - 1)?.let {
        if (masked) "Principal •••• · Interest ••••"
        else "Principal ${MoneyFormatter.formatPaise(it.principalComponentPaise)} · Interest ${MoneyFormatter.formatPaise(it.interestComponentPaise)}"
    }.orEmpty()
    val day = 86_400_000L
    val card = cards.firstOrNull { loan.lender.endsWith("••${it.card.lastFourDigits}") }
    // Card EMIs fall on their booking day (or the statement day); other loans on their payment day.
    val billedOn = card?.let { "Billed on ${it.card.bankName} ••${it.card.lastFourDigits}" }
    val rows = mutableListOf<LoanHistoryRow>()
    val today = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    var nextShown = false
    for (n in 1..loan.tenureMonths) {
        val due = loan.installmentDate(n)
        val tx = loan.installmentPayments?.get(n)
        val kind = when {
            loan.isInstallmentPaid(n) -> HistoryKind.Paid
            due < today -> HistoryKind.Unmatched
            nextShown -> HistoryKind.Upcoming
            else -> HistoryKind.Due.also { nextShown = true }
        }
        val detail = when {
            tx != null -> "Paid via ${tx.merchant.ifBlank { "bank debit" }} · due ${DateUtils.formatDayMonth(due)}"
            billedOn != null -> billedOn
            kind == HistoryKind.Unmatched -> "No linked debit"
            else -> ""
        }
        rows += LoanHistoryRow("EMI $n of ${loan.tenureMonths}", detail, tx?.timestampMillis ?: due,
            tx?.amountPaise ?: loan.emiAmountPaise, kind, split(n), tx?.id)
    }
    // Where it started: the card purchase converted to EMI (amount within Rs 100, within 60 days of booking).
    val origin = if (card != null) live.filter {
        it.creditCardId == card.card.id && kotlin.math.abs(it.amountPaise - loan.originalPrincipalPaise) <= 10_000 &&
            kotlin.math.abs(it.timestampMillis - loan.startDateMillis) <= 60 * day
    }.minByOrNull { kotlin.math.abs(it.amountPaise - loan.originalPrincipalPaise) } else null
    rows += if (origin != null) LoanHistoryRow("Purchase converted to EMI", origin.merchant, origin.timestampMillis, origin.amountPaise, HistoryKind.Started)
    else LoanHistoryRow(if (card != null) "EMI booked" else "Loan started", loan.lender, loan.startDateMillis, loan.originalPrincipalPaise, HistoryKind.Started)
    return rows
}

/** Annual rate (bps) at which the standard EMI formula gives [emi]. Bisection over 0–60%. */
private fun impliedRateBps(principal: Long, emi: Long, months: Int): Int {
    if (emi * months <= principal) return 0
    var lo = 0
    var hi = 6000
    while (hi - lo > 1) {
        val mid = (lo + hi) / 2
        if (LoanEmiCalculator.calculateMonthlyEmiPaise(principal, mid, months) < emi) lo = mid else hi = mid
    }
    return hi
}
