package com.example.ui.screens.planning

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.example.data.local.entity.SavingsGoalEntity
import com.example.domain.engine.LoanEmiCalculator
import com.example.ui.components.StitchAmountInput
import com.example.ui.components.StitchDateField
import com.example.ui.components.StitchDropdownField
import com.example.ui.components.StitchFieldPair
import com.example.ui.components.StitchFormField
import com.example.ui.components.StitchFormSheet
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchSwitchRow
import com.example.ui.screens.salary.DECIMAL
import com.example.ui.screens.salary.FormButtons
import com.example.ui.screens.salary.NUMBER
import com.example.ui.screens.salary.Note

private fun accountChoices(accounts: List<AccountEntity>, none: String): List<Pair<String?, String>> =
    listOf<Pair<String?, String>>(null to none) + accounts.map { it.id to it.name }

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
    fun save() {
        val paise = MoneyFormatter.parsePositiveRupeesToPaise(limitText)
        if (paise == null) {
            errorMsg = "Enter a valid positive budget limit in INR."
            return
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
    }

    StitchFormSheet(title = if (existing != null) "Edit budget" else "Create budget", onDismiss = onDismiss) {
        StitchAmountInput("Budget limit (INR)", limitText, { limitText = it; errorMsg = null }, "budget_limit") {
            Note("For ${DateUtils.formatMonthLabel(monthKey)}")
        }
        StitchFormField("Budget name", name, { name = it; errorMsg = null }, placeholder = "Dining", testTag = "budget_name")
        StitchDropdownField(
            "Category", listOf<Pair<String?, String>>(null to "All expenses") + expenseCats.map { it.id to it.name }, selectedCatId,
            { id -> selectedCatId = id; if (name.isBlank()) expenseCats.firstOrNull { it.id == id }?.let { name = it.name } }, testTag = "budget_category"
        )
        StitchDropdownField("Period", BudgetPeriodType.entries.map { it to it.label }, period, { period = it })
        StitchSwitchRow("Carry over what is left", rollover) { rollover = it }
        StitchGroupLabel("Alert me at", modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = alert50, onClick = { alert50 = !alert50 }, label = { Text("50%") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = alert75, onClick = { alert75 = !alert75 }, label = { Text("75%") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = alert90, onClick = { alert90 = !alert90 }, label = { Text("90%") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = alert100, onClick = { alert100 = !alert100 }, label = { Text("100%") }, modifier = Modifier.heightIn(min = 48.dp))
        }
        Note("Alerts are worked out on this phone. 50% shows in the app only; phone notifications start at 75%.")
        SheetErrorText(errorMsg)
        FormButtons("Save budget", ::save, onDismiss)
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
    fun save() {
        if (bankName.isBlank()) {
            errorMsg = "Enter the issuing bank name."
            return
        }
        if (last4.length != 4) {
            errorMsg = "Enter exactly 4 digits for the card identifier."
            return
        }
        val limit = MoneyFormatter.parsePositiveRupeesToPaise(limitText)
        if (limit == null) {
            errorMsg = "Enter a valid positive credit limit in INR."
            return
        }
        val stmt = if (statementText.isBlank()) 0L else MoneyFormatter.parseNonNegativeRupeesToPaise(statementText)
        if (stmt == null) {
            errorMsg = "Enter a valid non-negative statement balance."
            return
        }
        val bill = billingDay.toIntOrNull()
        val due = dueDay.toIntOrNull()
        // Banks may bill on 29–31; keep such a day when it was already on the card.
        fun allowed(day: Int?, current: Int?) = day != null && (day in 1..28 || day == current)
        if (bill == null || due == null || !allowed(bill, existing?.billingDayOfMonth) || !allowed(due, existing?.dueDayOfMonth)) {
            errorMsg = "Billing and due days must be between 1 and 28."
            return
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
            return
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
    }

    StitchFormSheet(title = if (existing != null) "Edit credit card" else "Add credit card", onDismiss = onDismiss) {
        StitchAmountInput("Credit limit (INR)", limitText, { limitText = it; errorMsg = null }, "card_limit")
        StitchFormField("Card name (optional)", nickname, { nickname = it }, placeholder = "Millennia", testTag = "card_name")
        StitchFieldPair(
            { StitchFormField("Issuer", bankName, { t -> bankName = t; errorMsg = null }, it, placeholder = "Bank name", testTag = "card_issuer") },
            {
                StitchFormField(
                    "Last 4 digits", last4, { t -> if (t.length <= 4 && t.all(Char::isDigit)) { last4 = t; errorMsg = null } },
                    it, placeholder = "0000", keyboardOptions = NUMBER, testTag = "card_last4"
                )
            }
        )
        StitchFieldPair(
            { StitchFormField("Statement day (1–28)", billingDay, { t -> if (t.length <= 2) billingDay = t.filter(Char::isDigit); errorMsg = null }, it, keyboardOptions = NUMBER, testTag = "card_billing_day") },
            { StitchFormField("Due day (1–28)", dueDay, { t -> if (t.length <= 2) dueDay = t.filter(Char::isDigit); errorMsg = null }, it, keyboardOptions = NUMBER, testTag = "card_due_day") }
        )
        // Statement amounts come from bills once a card exists, so editing leaves them alone.
        if (existing == null) StitchFormField("Current statement balance ₹ (optional)", statementText, { statementText = it; errorMsg = null }, keyboardOptions = DECIMAL, testTag = "card_statement")
        Note("Only the last 4 digits are kept. Never enter a full card number or CVV.")
        SheetErrorText(errorMsg)
        FormButtons("Save card", ::save, onDismiss)
    }
}

/** Records a bill payment that already happened: a transfer from the account to the card, never a second expense. */
@Composable
fun PayCardBillSheet(
    card: CreditCardEntity,
    outstandingPaise: Long,
    accounts: List<AccountEntity>,
    onPay: (String, Long) -> Unit,
    onDismiss: () -> Unit,
    error: String? = null
) {
    var amountText by remember { mutableStateOf(if (outstandingPaise > 0L) MoneyFormatter.paiseToEditableString(outstandingPaise) else "") }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    fun save() {
        val acct = selectedAccountId
        if (acct == null) {
            errorMsg = "Select a source account first."
            return
        }
        val paise = MoneyFormatter.parsePositiveRupeesToPaise(amountText)
        if (paise == null) {
            errorMsg = "Enter a valid positive payment amount."
            return
        }
        onPay(acct, paise)
    }

    StitchFormSheet(title = "Record bill payment", onDismiss = onDismiss) {
        StitchAmountInput("Paid to ${card.nickname.ifBlank { card.bankName }} ••${card.lastFourDigits}", amountText, { amountText = it; errorMsg = null }, "card_payment_amount")
        if (accounts.isEmpty()) SheetErrorText("Add a bank or wallet account before recording a card payment.", "no_account")
        else StitchDropdownField("Paid from", accounts.map { it.id to it.name }, selectedAccountId, { selectedAccountId = it; errorMsg = null }, testTag = "card_payment_account")
        Note("Counts as a transfer, because the purchases are already counted as spending. If the bank message already added this payment, link it from Pay card bill instead. OpenFinance does not move money.")
        SheetErrorText(errorMsg ?: error)
        FormButtons("Record payment", ::save, onDismiss)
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
    // The EMI day is kept apart from the first month, so a loan due on the 31st can start in a shorter month.
    var dueDay by remember { mutableStateOf(existing?.paymentDayOfMonth ?: prefillDay ?: 5) }
    var firstMonth by remember { mutableStateOf(DateUtils.monthKeyFromMillis(existing?.startDateMillis ?: System.currentTimeMillis())) }
    var verifiedText by remember { mutableStateOf(existing?.verifiedOutstandingPaise?.let(MoneyFormatter::paiseToEditableString).orEmpty()) }
    var loanType by remember { mutableStateOf(LoanType.entries.firstOrNull { it.name == existing?.loanType } ?: LoanType.PERSONAL) }
    var rateType by remember { mutableStateOf(InterestRateType.entries.firstOrNull { it.name == existing?.rateType } ?: InterestRateType.FIXED) }
    var linkedAcctId by remember { mutableStateOf(existing?.linkedAccountId) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun firstDue(): Long = DateUtils.monthBounds(firstMonth).first.withDayOfMonth(dueDay)
    fun save() {
        if (name.isBlank()) {
            errorMsg = "Enter a loan name."
            return
        }
        val principal = MoneyFormatter.parsePositiveRupeesToPaise(principalText)
        if (principal == null) {
            errorMsg = "Enter a valid positive principal amount."
            return
        }
        val emiGiven = if (emiText.isBlank()) null else MoneyFormatter.parsePositiveRupeesToPaise(emiText) ?: run {
            errorMsg = "Enter a valid monthly EMI."
            return
        }
        val rateVal = rateText.toDoubleOrNull()
        if ((rateVal == null && emiGiven == null) || (rateVal != null && (rateVal < 0.0 || rateVal > 60.0))) {
            errorMsg = "Enter a valid annual interest rate (0–60%), or the monthly EMI."
            return
        }
        val tenure = tenureText.toIntOrNull()
        if (tenure == null || tenure !in 1..1200 || tenure < (existing?.installmentPayments?.keys?.maxOrNull() ?: 0)) {
            errorMsg = "Enter 1–1,200 months and include every linked installment."
            return
        }
        val paid = paidText.toIntOrNull() ?: 0
        if (paid !in 0..tenure) {
            errorMsg = "EMIs already paid must be between 0 and the tenure."
            return
        }
        val linkedThrough = existing?.installmentPayments?.keys?.maxOrNull() ?: 0
        if (paid < linkedThrough) {
            errorMsg = "EMIs already paid can't be below linked installment $linkedThrough."
            return
        }
        val start = firstDue()
        val verified = if (verifiedText.isBlank()) {
            null
        } else {
            MoneyFormatter.parseNonNegativeRupeesToPaise(verifiedText) ?: run {
                errorMsg = "Enter a valid non-negative verified balance."
                return
            }
        }
        val rateBps = rateVal?.let { (it * 100.0).toInt() }
            ?: emiGiven?.let { impliedRateBps(principal, it, tenure) }
            ?: 0
        val emi = emiGiven ?: LoanEmiCalculator.calculateMonthlyEmiPaise(principal, rateBps, tenure)
        val now = System.currentTimeMillis()
        // Copying keeps what the form does not show, such as a foreclosed status and notes.
        onSave(
            (existing ?: LoanEntity(name = "", lender = "", originalPrincipalPaise = principal, interestRateBps = rateBps, emiAmountPaise = emi, startDateMillis = start, tenureMonths = tenure, paymentDayOfMonth = dueDay, createdAt = now)).copy(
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
    }

    StitchFormSheet(title = if (existing == null) "Add loan / EMI" else "Edit loan details", onDismiss = onDismiss) {
        StitchAmountInput("Amount borrowed (INR)", principalText, { principalText = it; errorMsg = null }, "loan_principal")
        StitchFormField("Loan name", name, { name = it; errorMsg = null }, placeholder = "Vehicle loan", testTag = "loan_name")
        StitchFieldPair(
            { StitchFormField("Lender", lender, { t -> lender = t }, it, placeholder = "Bank", testTag = "loan_lender") },
            { StitchDropdownField("Type", LoanType.entries.map { t -> t to t.label }, loanType, { t -> loanType = t }, it) }
        )
        StitchFieldPair(
            { StitchFormField("Interest (% p.a.)", rateText, { t -> rateText = t; errorMsg = null }, it, keyboardOptions = DECIMAL, testTag = "loan_rate") },
            { StitchFormField("Monthly EMI (₹)", emiText, { t -> emiText = t; errorMsg = null }, it, placeholder = "Worked out", keyboardOptions = DECIMAL, testTag = "loan_emi") }
        )
        Note("Fill in either one. The other is worked out for you.")
        StitchFieldPair(
            { StitchFormField("Tenure (months)", tenureText, { t -> tenureText = t.filter(Char::isDigit); errorMsg = null }, it, keyboardOptions = NUMBER, testTag = "loan_tenure") },
            { StitchDropdownField("Rate type", InterestRateType.entries.map { r -> r to r.label }, rateType, { r -> rateType = r }, it) }
        )
        StitchFieldPair(
            { StitchDateField("First EMI date", firstDue(), { t -> firstMonth = DateUtils.monthKeyFromMillis(t); dueDay = DateUtils.dayOfMonth(t); errorMsg = null }, it, future = true) },
            { StitchDropdownField("EMI day of the month", (1..31).map { d -> d to "$d" }, dueDay, { d -> dueDay = d; errorMsg = null }, it, testTag = "loan_day") }
        )
        StitchFormField("EMIs already paid", paidText, { paidText = it.filter(Char::isDigit); errorMsg = null }, keyboardOptions = NUMBER, testTag = "loan_paid")
        Note("Count the EMIs paid before you add this loan, so tracking starts at the right place.")
        StitchFormField("Balance confirmed by the lender ₹ (optional)", verifiedText, { verifiedText = it; errorMsg = null }, keyboardOptions = DECIMAL, testTag = "loan_verified")
        if (accounts.isNotEmpty()) StitchDropdownField("Paid from", accountChoices(accounts, "Not linked"), linkedAcctId, { linkedAcctId = it })
        SheetErrorText(errorMsg)
        FormButtons("Save loan", ::save, onDismiss)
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
    var deadline by remember { mutableLongStateOf(existing?.deadlineMillis ?: DateUtils.addMonths(System.currentTimeMillis(), 12)) }
    var category by remember { mutableStateOf(GoalCategory.entries.firstOrNull { it.name == existing?.category } ?: GoalCategory.GENERAL) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    fun save() {
        if (name.isBlank()) {
            errorMsg = "Enter a goal name."
            return
        }
        val target = MoneyFormatter.parsePositiveRupeesToPaise(targetText)
        if (target == null) {
            errorMsg = "Enter a valid positive target amount."
            return
        }
        if (deadline != existing?.deadlineMillis && deadline < DateUtils.addMonths(DateUtils.startOfDay(System.currentTimeMillis()), 1)) {
            errorMsg = "Choose a target date at least 1 month away."
            return
        }
        onSave(
            (existing ?: SavingsGoalEntity(name = "", targetAmountPaise = target, deadlineMillis = deadline))
                .copy(name = name.trim(), category = category.name, notes = notes.trim(), deadlineMillis = deadline)
                .withTarget(target)
        )
    }

    StitchFormSheet(title = if (existing != null) "Edit goal" else "Create savings goal", onDismiss = onDismiss) {
        StitchAmountInput("Target amount (INR)", targetText, { targetText = it; errorMsg = null }, "goal_target")
        StitchFormField("Goal name", name, { name = it; errorMsg = null }, placeholder = "Emergency fund", testTag = "goal_name")
        StitchFieldPair(
            { StitchDateField("Target date", deadline, { t -> deadline = t; errorMsg = null }, it, future = true) },
            { StitchDropdownField("Type", GoalCategory.entries.map { c -> c to c.label }, category, { c -> category = c }, it) }
        )
        StitchFormField("Description (optional)", notes, { notes = it }, singleLine = false, testTag = "goal_notes")
        Note(if (existing == null) "Already saved something? Add it as a contribution after saving the goal." else "Contributions stay as they are.")
        SheetErrorText(errorMsg)
        FormButtons(if (existing != null) "Save goal" else "Create goal", ::save, onDismiss)
    }
}

@Composable
fun GoalContributionSheet(
    goal: SavingsGoalEntity,
    accounts: List<AccountEntity>,
    onContribute: (Long, String?, String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var amtText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    fun save() {
        val paise = MoneyFormatter.parsePositiveRupeesToPaise(amtText)
        if (paise == null) {
            errorMsg = "Enter a valid positive contribution amount."
            return
        }
        onContribute(paise, selectedAccountId, notes.trim(), dateMillis)
    }

    StitchFormSheet(title = "Add contribution", onDismiss = onDismiss) {
        StitchAmountInput("Contribution to ${goal.name}", amtText, { amtText = it; errorMsg = null }, "contribution_amount")
        StitchFieldPair(
            { StitchDateField("Date", dateMillis, { t -> dateMillis = t }, it) },
            { StitchDropdownField("Source account", accountChoices(accounts, "Not set"), selectedAccountId, { a -> selectedAccountId = a }, it) }
        )
        StitchFormField("Notes (optional)", notes, { notes = it }, testTag = "contribution_notes")
        Note("Tracking only. The goal goes up, but no money moves and no account balance changes.")
        SheetErrorText(errorMsg)
        FormButtons("Record", ::save, onDismiss)
    }
}

/** Takes money back out of a goal's tracked total. */
@Composable
fun GoalWithdrawalSheet(goal: SavingsGoalEntity, masked: Boolean, onWithdraw: (Long) -> Unit, onDismiss: () -> Unit) {
    var amountText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    fun save() {
        val paise = MoneyFormatter.parseNonNegativeRupeesToPaise(amountText) ?: 0L
        when {
            paise <= 0L -> errorMsg = "Enter a positive amount."
            paise > goal.savedAmountPaise -> errorMsg = "Cannot withdraw more than allocated balance."
            else -> onWithdraw(paise)
        }
    }
    StitchFormSheet(title = "Withdraw from goal", onDismiss = onDismiss) {
        StitchAmountInput("Taken out of ${goal.name}", amountText, { amountText = it; errorMsg = null }, "withdraw_amount") {
            Note("${MoneyFormatter.formatPaise(goal.savedAmountPaise, masked)} saved so far")
        }
        Note("Tracking only. The goal goes down, but no money moves and no account balance changes.")
        SheetErrorText(errorMsg)
        FormButtons("Withdraw", ::save, onDismiss)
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
    var nextDue by remember { mutableLongStateOf(existing?.nextDueDateMillis ?: DateUtils.nextOccurrenceForDayOfMonth(10)) }
    var freq by remember { mutableStateOf(RecurrenceFrequency.entries.firstOrNull { it.name == existing?.frequency } ?: RecurrenceFrequency.MONTHLY) }
    var acctId by remember { mutableStateOf(if (existing != null) existing.accountId else accounts.firstOrNull()?.id) }
    var reminderDays by remember { mutableStateOf(existing?.reminderDaysBefore ?: 2) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    fun save() {
        if (title.isBlank()) {
            errorMsg = "Enter a title for this recurring bill."
            return
        }
        val amt = MoneyFormatter.parsePositiveRupeesToPaise(amountText)
        if (amt == null) {
            errorMsg = "Enter a valid positive amount in INR."
            return
        }
        val day = DateUtils.dayOfMonth(nextDue)
        if (day > 28 && nextDue != existing?.nextDueDateMillis) {
            errorMsg = "Choose a day from 1 to 28, so that every month has it."
            return
        }
        if (nextDue < DateUtils.startOfDay(System.currentTimeMillis()) && nextDue != existing?.nextDueDateMillis) {
            errorMsg = "Choose today or a later date."
            return
        }
        onSave(
            (existing ?: RecurringPaymentEntity(title = "", amountPaise = amt, nextDueDateMillis = nextDue)).copy(
                title = title.trim(),
                amountPaise = amt,
                frequency = freq.name,
                nextDueDateMillis = nextDue,
                accountId = acctId,
                reminderDaysBefore = reminderDays,
                isConfirmed = true
            )
        )
    }

    StitchFormSheet(title = if (existing != null) "Edit bill" else "Add recurring payment", onDismiss = onDismiss) {
        StitchAmountInput("Expected amount (INR)", amountText, { amountText = it; errorMsg = null }, "bill_amount")
        StitchFormField("Name", title, { title = it; errorMsg = null }, placeholder = "Rent, broadband", testTag = "bill_name")
        StitchFieldPair(
            { StitchDropdownField("Frequency", RecurrenceFrequency.entries.map { f -> f to f.label }, freq, { f -> freq = f }, it, testTag = "bill_frequency") },
            { StitchDateField("Next expected date", nextDue, { t -> nextDue = t; errorMsg = null }, it, future = true) }
        )
        if (accounts.isNotEmpty()) StitchDropdownField("Paid from", accountChoices(accounts, "Not set"), acctId, { acctId = it })
        StitchDropdownField("Remind me", (listOf(0, 1, 2, 3, 7) + reminderDays).distinct().sorted().map { it to reminderLabel(it) }, reminderDays, { reminderDays = it }, testTag = "bill_reminder")
        Note("Tracking only. OpenFinance never sets up mandates or pays bills.")
        SheetErrorText(errorMsg)
        FormButtons("Save", ::save, onDismiss)
    }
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

/** What paying extra would save, with the schedule it is measured against. Nothing is recorded. */
@Composable
fun LoanScheduleAndPrepaySheet(loan: LoanEntity, masked: Boolean, onDismiss: () -> Unit) {
    val schedule = remember(loan) { LoanEmiCalculator.generateSchedule(loan) }
    var extraMonthlyText by remember { mutableStateOf("2000") }
    var lumpSumText by remember { mutableStateOf("25000") }
    val parsedExtra = if (extraMonthlyText.isBlank()) 0L else MoneyFormatter.parseNonNegativeRupeesToPaise(extraMonthlyText)
    val parsedLump = if (lumpSumText.isBlank()) 0L else MoneyFormatter.parseNonNegativeRupeesToPaise(lumpSumText)
    val simResult = remember(loan, parsedExtra, parsedLump) {
        LoanEmiCalculator.simulateEarlyRepayment(loan = loan, extraMonthlyPaise = parsedExtra ?: 0L, lumpSumPrepaymentPaise = parsedLump ?: 0L)
    }
    StitchFormSheet(title = "Prepayment simulator", onDismiss = onDismiss, scrollableContent = false) {
        LazyColumn(Modifier.testTag("prepay_simulator")) {
            item {
                Note(loan.name)
                StitchFieldPair(
                    { StitchFormField("Extra each month (₹)", extraMonthlyText, { t -> extraMonthlyText = t }, it, keyboardOptions = DECIMAL, testTag = "prepay_extra") },
                    { StitchFormField("One-time payment (₹)", lumpSumText, { t -> lumpSumText = t }, it, keyboardOptions = DECIMAL, testTag = "prepay_lump") }
                )
                if (parsedExtra == null || parsedLump == null) SheetErrorText("Enter valid non-negative prepayment amounts.")
                else {
                    StitchGroupLabel("What you would save", modifier = Modifier.padding(top = 20.dp))
                    StitchKeyValue("Months saved", "${simResult.monthsSaved}")
                    StitchKeyValue("Interest saved", simResult.interestSavedPaise, masked)
                    StitchKeyValue("Loan ends", DateUtils.formatShortMonth(DateUtils.monthKeyFromMillis(simResult.newCompletionDateMillis)))
                    Note("An estimate. Nothing is paid or recorded. Lenders may charge for paying early.", Modifier.padding(top = 8.dp))
                }
                StitchGroupLabel("Current schedule · ${schedule.size} EMIs", modifier = Modifier.padding(top = 20.dp))
            }
            items(schedule, key = { it.installmentNumber }) { row ->
                StitchKeyValue(
                    "#${row.installmentNumber}" + if (row.isPaid) " · Paid" else "",
                    "Principal ${MoneyFormatter.formatPaise(row.principalComponentPaise, masked)}\nInterest ${MoneyFormatter.formatPaise(row.interestComponentPaise, masked)}"
                )
            }
        }
    }
}
