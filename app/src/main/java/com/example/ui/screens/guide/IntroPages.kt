package com.example.ui.screens.guide

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountType
import com.example.data.preferences.ThemeMode
import com.example.ui.components.StitchAmountInput
import com.example.ui.components.StitchChoiceTile
import com.example.ui.components.StitchDropdownField
import com.example.ui.components.StitchFormField
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchTag
import com.example.ui.components.shortLabel
import com.example.ui.screens.data.ChoiceRow
import com.example.ui.screens.data.Lead
import com.example.ui.screens.data.MainButton
import com.example.ui.screens.data.QuietButton
import com.example.ui.screens.data.good
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row

// The four-step introduction

@Composable
internal fun WelcomePage(go: (String) -> Unit, onExisting: () -> Unit) = GuidePage("guide_welcome", { MainButton("Continue introduction", "guide_next") { go("how") }; QuietButton("Restore or import existing data", "guide_existing", onExisting) }) {
    item { Opening("YOUR MONEY. YOUR DEVICE. YOUR CONTROL.", "Personal finance, kept strictly on your phone", "OpenFinance is a local-first ledger for Indian personal finance. Track accounts, budgets, salary and documents without a cloud account or bank login.", step = 1, large = true); StitchHairline() }
    item { FactRow("Your money, your device", "Every record stays in OpenFinance's own encrypted storage.", icon = Icons.Outlined.PhoneAndroid) }
    item { FactRow("Complete financial visibility", "Accounts, spending, budgets, salary, savings and insights in one place.", icon = Icons.Outlined.AccountBalanceWallet) }
    item { FactRow("Privacy by design", "Clear ownership, an optional app lock, and permissions explained first.", icon = Icons.Outlined.VerifiedUser) }
}

@Composable
internal fun HowPage(go: (String) -> Unit, onBack: () -> Unit) = GuidePage("guide_how", { MainButton("Continue to financial overview", "guide_next") { go("visibility") }; QuietButton("Back", "guide_back", onBack) }) {
    item { Opening(null, "A calm ledger, not a bank or payment app", "OpenFinance helps you record, organise and understand your finances. It never moves money, starts UPI payments or asks for bank passwords.", step = 2); StitchHairline() }
    item { FactRow("Personal financial tracking", "Expenses, income, transfers, budgets, EMIs, payslips and EPF.", "Included") }
    item { FactRow("Banking and UPI payments", "OpenFinance doesn't hold funds or process payments.", "Not a bank", MaterialTheme.colorScheme.onSurfaceVariant) }
    if (BuildConfig.DIRECT) item { FactRow("Reading bank messages", "Off until you allow it. Read on this phone to fill in entries for you.", "Optional", MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
internal fun VisibilityPage(go: (String) -> Unit, onBack: () -> Unit) = GuidePage("guide_visibility", { MainButton("Continue to privacy by design", "guide_next") { go("private") }; QuietButton("Back", "guide_back", onBack) }) {
    item { Opening(null, "Everything from daily spends to long-term EPF", "Start with one account and add more only when you need it. Every part works from the same ledger.", step = 3); StitchHairline() }
    item { FactRow("Activity and accounts", "Bank balances, credit cards, loans and EMIs", icon = Icons.AutoMirrored.Outlined.ReceiptLong) }
    item { FactRow("Planning and goals", "Monthly budgets, savings targets and reminders", icon = Icons.Outlined.Savings) }
    item { FactRow("Salary, payslips and EPF", "Payslip files, pay checks and provident fund", icon = Icons.Outlined.Description) }
    item { FactRow("Insights", "Net worth, cash flow and reports", icon = Icons.Outlined.Assessment) }
}

@Composable
internal fun PrivateByDesignPage(go: (String) -> Unit, onBack: () -> Unit) = GuidePage("guide_private", { MainButton("Begin initial setup", "guide_next") { go("ready") }; QuietButton("Back", "guide_back", onBack) }) {
    item { Opening(null, "No account required. No hidden telemetry.", "You never have to sign in or upload your ledger. Android permissions are asked for only when you use something that needs them.", step = 4) }
    item { Aside("Zero cloud dependency", "Encrypted .ofbak backups, CSV, JSON and PDF exports and the app lock are in Settings whenever you want them. Google Drive, Gmail and AI are optional and off.", "Local-first") }
}

@Composable
internal fun ReadyPage(go: (String) -> Unit, onSkip: () -> Unit) = GuidePage("guide_ready", { MainButton("Configure preferences", "guide_next") { go("setup") }; QuietButton("Skip setup and open OpenFinance", "guide_skip_setup", onSkip) }) {
    item { Opening("Introduction complete", "Tailor OpenFinance to your preferences", "Look over your settings and add a first account, or go straight to an empty ledger.") }
    item { Aside("Recommended defaults", "Every step is optional and can be changed later in Settings without affecting your records.", "INR (₹) · India") }
}

// Setup

@Composable
internal fun SetupPage(go: (String) -> Unit, onGuided: () -> Unit, onDefaults: () -> Unit) = GuidePage("guide_setup") {
    item { Opening("Optional setup", null, "Look at each step or change it. No personal details or bank logins are needed."); StitchHairline() }
    item { LinkRow("Personal preferences", "Light or dark theme, hidden balances", "setup_personal") { go("personal") } }
    item { LinkRow("Currency & locale", "INR (₹) · India", "setup_currency") { go("currency") } }
    item { LinkRow("Financial preferences", "Calendar month, April to March year", "setup_financial") { go("financial") } }
    item { LinkRow("First account", "Optional starting account and balance", "setup_account") { go("account") } }
    item { LinkRow("Local storage & import", "Offline use and existing backups", "setup_local") { go("local") } }
    item { LinkRow("Permissions", "What each one is for", "setup_permissions") { go("permissions") } }
    item { LinkRow("App lock", "PIN and fingerprint", "setup_lock") { go("lock") } }
    item { MainButton("Start guided setup", "setup_guided", onClick = onGuided); QuietButton("Use recommended defaults", "setup_defaults", onDefaults) }
}

@Composable
internal fun PersonalPage(s: GuideState, onTheme: (ThemeMode) -> Unit, onHide: (Boolean) -> Unit, next: String, onNext: () -> Unit) = GuidePage("guide_personal", { MainButton(next, "guide_next", onClick = onNext) }) {
    item { Opening("Appearance", null, "Changes show at once. More options are in Settings, under Appearance & Motion."); StitchHairline() }
    items(ThemeMode.entries) { m -> ChoiceRow(m.label, "", s.prefs.themeMode == m, "theme_${m.name}") { onTheme(m) } }
    item { com.example.ui.screens.data.TickRow("Hide balances", "Shows dots instead of amounts until you tap the eye on Home", s.prefs.hideBalances, "setup_hide", onChange = onHide) }
}

@Composable
internal fun CurrencyPage(next: String, onNext: () -> Unit) = GuidePage("guide_currency", { MainButton(next, "guide_next", onClick = onNext) }) {
    item { Lead("Formatting preview", MoneyFormatter.formatPaise(1_24_500_00L, includeDecimalWhenWhole = true), "${DateUtils.formatShortDate(System.currentTimeMillis())} · India (en-IN)") }
    item { StitchHairline(Modifier.padding(top = 20.dp)); FactRow("Primary currency", "Indian Rupee", "INR (₹)") }
    item { FactRow("Number grouping", "Lakhs and crores, as in 1,00,000", "Indian") }
    item { FactRow("Date format", "Day, month, year", DateUtils.formatShortDate(System.currentTimeMillis())) }
    item { Note("OpenFinance is made for Indian rupees, so these are fixed.", Modifier.padding(top = 12.dp)) }
}

@Composable
internal fun FinancialPage(next: String, onNext: () -> Unit) = GuidePage("guide_financial", { MainButton(next, "guide_next", onClick = onNext) }) {
    item { Opening("How months and years are counted", null, "Budgets, reports and salary all use the same calendar."); StitchHairline() }
    item { FactRow("Financial month", "Budgets and cash flow run from the 1st", "1st") }
    item { FactRow("Financial year", "Annual summaries and salary, as used in India", "Apr–Mar") }
    item { FactRow("Salary timing", "Paid in the same month or the next. Set it with your salary, in Salary & income", "Per salary", MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
internal fun SummaryPage(s: GuideState, next: String, onNext: () -> Unit, onEdit: () -> Unit) = GuidePage("guide_summary", { MainButton(next, "guide_next", onClick = onNext); QuietButton("Edit preferences", "guide_edit", onEdit) }) {
    item { Opening("Configuration ready", null, "Your preferences are saved on this phone. You can change them later in Settings."); StitchHairline() }
    item { StitchKeyValue("Currency and region", "INR (₹) · India") }
    item { StitchKeyValue("Numbers and dates", "${MoneyFormatter.formatPaise(1_24_500_00L).removePrefix("₹")} · ${DateUtils.formatShortDate(System.currentTimeMillis())}") }
    item { StitchKeyValue("Financial month", "1st · Apr–Mar year") }
    item { StitchKeyValue("Theme", s.prefs.themeMode.label) }
    item { StitchKeyValue("Starting point", if (s.accounts.isEmpty()) "Empty, ready to add" else "${s.accounts.size} ${if (s.accounts.size == 1) "account" else "accounts"}") }
}

@Composable
internal fun LocalSetupPage(go: (String) -> Unit, next: String, onNext: () -> Unit) = GuidePage("guide_local", { MainButton(next, "guide_next", onClick = onNext) }) {
    item { Opening("On-device database", null, "OpenFinance keeps its own encrypted database on your phone. No sign-up, cloud sync or bank connection is needed."); StitchHairline() }
    item { LinkRow("How local storage works", "App storage, backups and a new phone", "local_storage") { go("storage") } }
    item { LinkRow("Offline capabilities", "What works offline and what needs internet", "local_offline") { go("offline") } }
    item { LinkRow("Import or start fresh", "Restore a backup, import a CSV or begin empty", "local_data") { go("start") } }
}

@Composable
internal fun OfflinePage() = GuidePage("guide_offline") {
    item { Opening("Designed to work offline", null, "Recording, budgets, salary checks and local backups run without internet."); StitchHairline() }
    item { FactRow("Transactions, accounts and budgets", "Recording, editing and insights", "Offline") }
    item { FactRow("Backups and exports", "Written straight to the folder you choose", "Offline") }
    if (BuildConfig.DIRECT) item { FactRow("Bank messages", "Read and understood on this phone", "Offline") }
    val quiet = "Needs internet"
    item { FactRow("Google Drive and Gmail", "Only after you connect them", quiet, MaterialTheme.colorScheme.onSurfaceVariant) }
    item { FactRow("AI assistant and connected apps", "Only with your own key or sign-in", quiet, MaterialTheme.colorScheme.onSurfaceVariant) }
    item { FactRow(if (BuildConfig.DIRECT) "Update check and fund prices" else "Fund prices", if (BuildConfig.DIRECT) "Looks for new versions, and prices for funds you add" else "Prices for funds you add", quiet, MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
internal fun StartingDataPage(onRestore: () -> Unit, onImport: () -> Unit, next: String, onNext: () -> Unit) = GuidePage("guide_start", { MainButton(next, "guide_next", onClick = onNext) }) {
    item { Opening("Choose how to begin", null, "Start empty, bring back an encrypted backup, or import a bank statement."); StitchHairline() }
    item { LinkRow("Restore a backup", "Coming from another phone (.ofbak, .pwbackup, .json)", "start_restore", onRestore) }
    item { LinkRow("Import a CSV statement", "Checked for duplicates before anything is added", "start_import", onImport) }
}

// First records

private val rupeeKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)

@Composable
private fun ErrorLine(error: String?) { error?.let { Note(it, Modifier.padding(top = 8.dp).testTag("guide_error").semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.colorScheme.error) } }

@Composable
internal fun FirstAccountPage(onSave: (String, String, Long) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(AccountType.SAVINGS.name) }
    var amount by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    GuidePage("guide_account") {
        item { Opening("STEP 1 OF 4 · OPTIONAL", "Create a local account ledger", "No bank login needed. Enter a name and what is in the account now.") }
        item {
            StitchDropdownField("Account type", AccountType.entries.map { it.name to it.label }, type, { type = it }, testTag = "account_type")
            StitchFormField("Account name", name, { name = it; error = null }, placeholder = "e.g. Primary Savings", testTag = "account_name", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            StitchFormField("Balance now (₹)", amount, { amount = it; error = null }, placeholder = "0.00", testTag = "account_balance", keyboardOptions = rupeeKeyboard)
            ErrorLine(error)
            MainButton("Save account and continue", "guide_save") {
                val paise = if (amount.isBlank()) 0L else MoneyFormatter.parseRupeesToPaise(amount)
                error = when { name.isBlank() -> "Give the account a name."; paise == null -> "Enter the balance as a number, such as 12500.50."; else -> null }
                if (error == null) onSave(name, type, paise!!)
            }
        }
    }
}

@Composable
internal fun FirstEntryPage(s: GuideState, onSave: (Boolean, Long, String?, String?, String) -> Unit) {
    var income by rememberSaveable { mutableStateOf(false) }
    var amount by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val where = account ?: s.accounts.firstOrNull()?.id
    GuidePage("guide_entry") {
        item { Opening("STEP 2 OF 4 · OPTIONAL", "Log your first entry", "Try a recent expense or some income. You can edit or delete it at any time.") }
        item {
            Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StitchChoiceTile("Expense", !income, { income = false; category = null }, Modifier.weight(1f).testTag("entry_expense"))
                StitchChoiceTile("Income", income, { income = true; category = null }, Modifier.weight(1f).testTag("entry_income"))
            }
            StitchAmountInput("Amount", amount, { amount = it; error = null }, "entry_amount")
            val type = if (income) "INCOME" else "EXPENSE"
            StitchDropdownField("Category", s.categories.filter { it.type == type }.map { it.id as String? to it.name }, category, { category = it }, placeholder = "Choose one, or leave it for later", testTag = "entry_category")
            if (s.accounts.isNotEmpty()) StitchDropdownField("Account", s.accounts.map { it.id as String? to it.shortLabel() }, where, { account = it }, testTag = "entry_account")
            StitchFormField("Note (optional)", note, { note = it }, placeholder = "e.g. Morning groceries", testTag = "entry_note", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            ErrorLine(error)
            MainButton("Save entry and continue", "guide_save") {
                val paise = MoneyFormatter.parsePositiveRupeesToPaise(amount)
                error = if (paise == null) "Enter an amount above zero." else null
                if (paise != null) onSave(income, paise, category, where, note)
            }
        }
    }
}

@Composable
internal fun FirstBudgetPage(s: GuideState, onSave: (String, Long) -> Unit) {
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    GuidePage("guide_budget") {
        item { Opening("STEP 3 OF 4 · OPTIONAL", "Set a calm monthly guardrail", "Start with one category you want to keep an eye on. Change or remove the limit at any time.") }
        item {
            StitchDropdownField("Category", s.categories.filter { it.type == "EXPENSE" }.map { it.id as String? to it.name }, category, { category = it; error = null }, testTag = "budget_category")
            StitchFormField("Monthly limit (₹)", amount, { amount = it; error = null }, placeholder = "0", testTag = "budget_limit", keyboardOptions = rupeeKeyboard)
            ErrorLine(error)
            MainButton("Save budget and continue", "guide_save") {
                val paise = MoneyFormatter.parsePositiveRupeesToPaise(amount)
                error = when { category == null -> "Choose a category."; paise == null -> "Enter a limit above zero."; else -> null }
                if (error == null) onSave(category!!, paise!!)
            }
        }
    }
}

@Composable
internal fun FirstGoalPage(onSave: (String, Long, Long) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var months by rememberSaveable { mutableStateOf(12) }
    var error by remember { mutableStateOf<String?>(null) }
    GuidePage("guide_goal") {
        item { Opening("STEP 4 OF 4 · OPTIONAL", "Define a target reserve", "Track an emergency fund, tax money or a milestone. The money itself stays in your bank.") }
        item {
            StitchFormField("Goal name", name, { name = it; error = null }, placeholder = "e.g. Emergency reserve", testTag = "goal_name", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            StitchFormField("Target amount (₹)", amount, { amount = it; error = null }, placeholder = "0", testTag = "goal_amount", keyboardOptions = rupeeKeyboard)
            StitchDropdownField("Reach it in", listOf(3, 6, 12, 24, 36).map { it to "$it months" }, months, { months = it }, testTag = "goal_months")
            ErrorLine(error)
            MainButton("Save goal and continue", "guide_save") {
                val paise = MoneyFormatter.parsePositiveRupeesToPaise(amount)
                error = when { name.isBlank() -> "Give the goal a name."; paise == null -> "Enter a target above zero."; else -> null }
                if (error == null) onSave(name, paise!!, DateUtils.addMonths(System.currentTimeMillis(), months))
            }
        }
    }
}

// Where things stand

@Composable
internal fun CompletePage(s: GuideState, onNext: () -> Unit) = GuidePage("guide_complete", { MainButton("Open my dashboard", "guide_next", onClick = onNext) }) {
    item { Opening("YOUR WORKSPACE IS READY", "Everything is set up on this phone", "You can change any preference, permission or lock setting later in Settings."); StitchHairline() }
    item { StitchKeyValue("Currency and locale", "INR (₹) · India") }
    item { StitchKeyValue("Storage", "On this phone, encrypted", good()) }
    item { StitchKeyValue("App lock", lockLabel(s), if (s.prefs.hasAppPin) good() else MaterialTheme.colorScheme.onSurfaceVariant) }
    if (s.open.isNotEmpty()) item { Note("Still open: ${s.open.joinToString { it.title.lowercase() }}. Home reminds you, and you can dismiss that.", Modifier.padding(top = 12.dp)) }
}

internal fun lockLabel(s: GuideState) = when { !s.prefs.hasAppPin -> "Off"; s.prefs.biometricEnabled -> "PIN and fingerprint"; else -> "PIN" }

@Composable
internal fun DashboardWelcomePage(onHome: () -> Unit, onChecklist: () -> Unit) = GuidePage("guide_dashboard", { MainButton("Go to Home", "guide_next", onClick = onHome); QuietButton("See the checklist", "guide_checklist", onChecklist) }) {
    item {
        androidx.compose.material3.Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 16.dp))
        Opening("YOUR MONEY. YOUR DEVICE. YOUR CONTROL.", "Welcome to your dashboard", "Your private ledger is ready. Home shows where you stand; Activity, Insights, Planning and Settings hold the rest.")
    }
}

@Composable
internal fun ChecklistPage(s: GuideState, go: (String) -> Unit) = GuidePage("guide_checklist_page") {
    item { Opening("OPTIONAL GUIDE · ${s.checklist.count { it in s.done }} OF ${s.checklist.size}", "Build your finance workspace at your pace", "Every step is optional. Do them in any order."); StitchHairline() }
    items(s.checklist) { step -> StepRow(step, step in s.done) { go(step.page) } }
    item { QuietButton("Read the terminology guide", "checklist_terms") { go("terms") } }
}

@Composable
internal fun StepRow(step: SetupStep, done: Boolean, onOpen: () -> Unit) = StitchListRow(
    step.title, supporting = step.detail, onClick = onOpen, showBottomDivider = true, modifier = Modifier.testTag("step_${step.name}"),
    trailing = { if (done) StitchTag("Done", good()) else com.example.ui.components.StitchChevron() }
)

@Composable
internal fun ProgressPage(s: GuideState, go: (String) -> Unit, onHome: () -> Unit) = GuidePage("guide_progress") {
    item { Opening("WORKSPACE STATUS", "What you have set up so far", "The basics are ready. Do the rest whenever it suits you."); StitchHairline() }
    item { StitchKeyValue("Local vault and rupees", "Ready", good()) }
    item { StitchKeyValue("App lock", lockLabel(s), if (s.prefs.hasAppPin) good() else MaterialTheme.colorScheme.onSurfaceVariant) }
    items(s.checklist) { StitchKeyValue(it.title, if (it in s.done) "Done" else "Open", if (it in s.done) good() else MaterialTheme.colorScheme.onSurfaceVariant) }
    item { MainButton("View summary", "progress_summary") { go("complete") }; QuietButton("Return to Home", "progress_home", onHome) }
}

@Composable
internal fun ResumePage(s: GuideState, go: (String) -> Unit, onDismiss: () -> Unit) = GuidePage("guide_resume") {
    item { Opening("OPTIONAL STEPS LEFT OPEN", if (s.open.isEmpty()) "Nothing left to do" else "Pick up where you left off", if (s.open.isEmpty()) "You finished every step." else "Do any of these now, or dismiss the reminder for good."); StitchHairline() }
    items(s.open) { step -> StepRow(step, false) { go(step.page) } }
    item { QuietButton("Dismiss reminder", "resume_dismiss", onDismiss) }
}
