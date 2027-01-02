# Original screen inventory, before the Stitch redesign

*Read-only audit, 2027-01-02. Original app: commit `faefebe` (v1.0.52, 2026-12-28). Current app: `9ecb450` on `stitch_revamp`.*

**115 entries:** 36 screens, 24 sheets, 39 dialogs, 3 pickers and menus, 4 home-screen widgets, and 9 interfaces drawn by Android or other apps.

## How to read this

- **Screen** covers the five tabs, their inner tabs and the Settings areas. The original app had five routes in code; everything else was a tab, a pane or a sheet inside them.
- **States** such as empty or failed are listed with their screen and aren't counted.
- **Two exceptions** to counting only separate destinations: learned payee rules and the local MCP server are parts of a page, but have functions and data of their own. They are counted as screens so that they aren't lost.
- Paths are below `app/src/main/java/com/example/`, and `ui/screens/` is left out. Line numbers belong to commit `faefebe`.
- The app was a single activity in Compose, with no fragments or XML screens.

## Totals by area

| Area | Screens | Sheets | Dialogs | Pickers | Widgets | System | Total |
|---|---|---|---|---|---|---|---|
| Home | 1 | 1 | 0 | 0 | 0 | 0 | 2 |
| Security | 1 | 0 | 0 | 0 | 0 | 0 | 1 |
| Updates | 0 | 2 | 0 | 0 | 0 | 0 | 2 |
| Widgets | 0 | 0 | 0 | 0 | 4 | 0 | 4 |
| Activity | 5 | 3 | 5 | 1 | 0 | 0 | 14 |
| Confirmations | 0 | 0 | 14 | 0 | 0 | 0 | 14 |
| Insights | 6 | 0 | 3 | 1 | 0 | 0 | 10 |
| AI | 0 | 2 | 0 | 0 | 0 | 0 | 2 |
| Planning | 6 | 13 | 4 | 0 | 0 | 0 | 23 |
| Settings | 17 | 3 | 13 | 1 | 0 | 0 | 34 |
| System | 0 | 0 | 0 | 0 | 0 | 9 | 9 |
| **Total** | 36 | 24 | 39 | 3 | 4 | 9 | 115 |

## Home

*Data and engines: All money tables; `AccountingEngine`, `PlanningEngine`.*

### HOM-01 Home dashboard

- **Kind:** screen
- **Opened from:** Home tab
- **Source:** `home/HomeScreen.kt:117`, in `HomeScreen`
- **Purpose and actions:** Cash, debt and month figures; alerts, bank SMS sync, month change, quick add, accounts carousel, budgets, upcoming bills, goals, recent entries; sample data on first run
- **States and checks:** Empty/first run, syncing, detections awaiting review, hidden balances, pull to refresh

### HOM-02 Financial alerts

- **Kind:** sheet
- **Opened from:** Home → bell
- **Source:** `home/HomeScreen.kt:723`, in `HomeScreen`
- **Purpose and actions:** List of overdue, over-budget and low-balance alerts
- **States and checks:** None: "Everything looks healthy"

## Security

*Data and engines: Preferences; `PinHasher`.*

### LCK-01 App lock screen

- **Kind:** screen
- **Opened from:** App start when a PIN is set
- **Source:** `ui/AppLockOverlay.kt:117`, in `AppLockOverlay`
- **Purpose and actions:** Enter PIN or use the fingerprint
- **States and checks:** Wrong PIN, no fingerprint

## Updates

*Data and engines: GitHub releases.*

### UPD-01 What's new

- **Kind:** sheet
- **Opened from:** First start after an update
- **Source:** `ui/ReleaseSheets.kt:96`, in `ReleaseSheetsHost`
- **Purpose and actions:** Release notes of the versions since the last one; Got it
- **States and checks:** None on a first install

### UPD-02 Update available

- **Kind:** sheet
- **Opened from:** App start when a newer release exists
- **Source:** `ui/ReleaseSheets.kt:108`, in `ReleaseSheetsHost`
- **Purpose and actions:** Read notes, download and install, allow installs, or Not now
- **States and checks:** Downloading with progress, ready to install, failed, no APK

## Widgets

*Data and engines: Accounts, cards, loans, bills; `AccountingEngine`.*

### WID-01 Balance and debt widget

- **Kind:** widget
- **Opened from:** Android widget picker
- **Source:** `platform/widgets/OpenFinanceWidgets.kt:130`, in `BalanceWidget`
- **Purpose and actions:** Available cash, savings against debt, net position; opens the app
- **States and checks:** App Lock on: amounts hidden; small and tall sizes

### WID-02 Upcoming bills widget

- **Kind:** widget
- **Opened from:** Android widget picker
- **Source:** `platform/widgets/OpenFinanceWidgets.kt:181`, in `BillsWidget`
- **Purpose and actions:** Next bills with due labels; opens Planning
- **States and checks:** App Lock on, nothing due, overdue

### WID-03 This month widget

- **Kind:** widget
- **Opened from:** Android widget picker
- **Source:** `platform/widgets/OpenFinanceWidgets.kt:219`, in `MonthWidget`
- **Purpose and actions:** Spent, income and net this month
- **States and checks:** App Lock on

### WID-04 Card due widget

- **Kind:** widget
- **Opened from:** Android widget picker
- **Source:** `platform/widgets/OpenFinanceWidgets.kt:249`, in `CardDueWidget`
- **Purpose and actions:** Next card bill and due day
- **States and checks:** App Lock on, no card bill due

## Activity

*Data and engines: Transactions, splits, categories, detections, payee rules, person debts.*

### ACT-01 Transactions ledger

- **Kind:** screen
- **Opened from:** Activity → Transactions
- **Source:** `activity/ActivityScreen.kt:917`, in `TransactionsLedgerTab`
- **Purpose and actions:** Search, filter by type, account, date, tag and sort; select several entries to mark reviewed or delete; AI auto-categorise; add
- **States and checks:** No match, categorising with progress, selection mode, hidden amounts

### ACT-02 Review queue

- **Kind:** screen
- **Opened from:** Activity → Review
- **Source:** `activity/ActivityScreen.kt:1246`, in `ReviewQueueTab`
- **Purpose and actions:** Approve, edit or dismiss detected entries; pick a category or mark as transfer
- **States and checks:** Queue clear, category needed, confidence, pending

### ACT-03 Categories

- **Kind:** screen
- **Opened from:** Activity → Categories
- **Source:** `activity/ActivityScreen.kt:1444`, in `CategoriesManagerTab`
- **Purpose and actions:** Expense and income categories; add, archive
- **States and checks:** Built-in categories cannot be removed

### ACT-04 Learned payee rules

- **Kind:** screen
- **Opened from:** Activity → Categories, lower part
- **Source:** `activity/LearnedRulesSection.kt:46`, in `LearnedRulesSection`
- **Purpose and actions:** Search, edit and delete what the app remembers per UPI ID or merchant
- **States and checks:** No rules, no match, made by you or by AI

### ACT-05 Money lent and borrowed

- **Kind:** screen
- **Opened from:** Activity → IOUs
- **Source:** `activity/ActivityDebtsAndInspect.kt:201`, in `PersonDebtsTab`
- **Purpose and actions:** Totals owed each way, open and settled people; add, settle, delete
- **States and checks:** No records, partly settled, due, settled

### ACT-06 Add or edit an entry

- **Kind:** sheet
- **Opened from:** Home and Activity → add; entry → Edit
- **Source:** `ui/components/TransactionEditorDialog.kt:99`, in `TransactionEditorSheet`
- **Purpose and actions:** Type, amount, payee, account or card, category, method, date, notes; split; card bill payment; refund or reversal linked to the original; pending; receipt; tags; warranty
- **States and checks:** Each field error, splits not adding up, attachment that cannot be encrypted

### ACT-07 Entry details

- **Kind:** sheet
- **Opened from:** Tap an entry
- **Source:** `activity/ActivityScreen.kt:546`, in `ActivityScreen`
- **Purpose and actions:** All details; file under a category; open receipt; track as IOU; edit; delete
- **States and checks:** Uncategorised, split, receipt, warranty running or expired

### ACT-08 Approve a detected entry

- **Kind:** sheet
- **Opened from:** Review → Edit or Pick category
- **Source:** `activity/ActivityScreen.kt:1554`, in `EditApproveDetectionSheet`
- **Purpose and actions:** Payee, type, account or card, category, then post to the ledger
- **States and checks:** Category missing, account missing

### ACT-09 Paste a bank SMS

- **Kind:** dialog
- **Opened from:** Activity → Paste bank SMS
- **Source:** `activity/ActivityScreen.kt:826`, in `ActivityScreen`
- **Purpose and actions:** Paste text, read it into the review queue
- **States and checks:** Nothing recognised

### ACT-10 New category

- **Kind:** dialog
- **Opened from:** Activity → Categories → Add
- **Source:** `activity/ActivityScreen.kt:874`, in `ActivityScreen`
- **Purpose and actions:** Name and expense or income
- **States and checks:** Empty name

### ACT-11 Edit a payee rule

- **Kind:** dialog
- **Opened from:** Learned rules → edit
- **Source:** `activity/LearnedRulesSection.kt:181`, in `EditPayeeRuleDialog`
- **Purpose and actions:** Clean name, tags, category
- **States and checks:** No category

### ACT-12 Record lending or borrowing

- **Kind:** dialog
- **Opened from:** IOUs → Add; entry → Track IOU
- **Source:** `activity/ActivityDebtsAndInspect.kt:339`, in `AddPersonDebtDialog`
- **Purpose and actions:** Lent or borrowed, person, amount, due, note
- **States and checks:** Field errors

### ACT-13 Settle with a person

- **Kind:** dialog
- **Opened from:** IOUs → Settle
- **Source:** `activity/ActivityDebtsAndInspect.kt:424`, in `SettlePersonDebtDialog`
- **Purpose and actions:** Part or full amount
- **States and checks:** More than owed

### ACT-14 Ledger date range

- **Kind:** picker
- **Opened from:** Activity → Date Range
- **Source:** `activity/ActivityScreen.kt:452`, in `ActivityScreen`
- **Purpose and actions:** Choose, apply or clear a range
- **States and checks:** No range

## Confirmations

*Data and engines: The record named.*

### CNF-01 Delete transaction

- **Kind:** dialog
- **Opened from:** Entry → Delete
- **Source:** `activity/ActivityScreen.kt:784`, in `ActivityScreen`
- **Purpose and actions:** Confirm or cancel

### CNF-02 Remove IOU

- **Kind:** dialog
- **Opened from:** IOUs → remove
- **Source:** `activity/ActivityScreen.kt:772`, in `ActivityScreen`
- **Purpose and actions:** Confirm or cancel

### CNF-03 Remove category

- **Kind:** dialog
- **Opened from:** Categories → remove
- **Source:** `activity/ActivityScreen.kt:796`, in `ActivityScreen`
- **Purpose and actions:** Archive; entries stay

### CNF-04 Remove investment

- **Kind:** dialog
- **Opened from:** Net worth → delete
- **Source:** `insights/InsightsScreen.kt:349`, in `InsightsScreen`
- **Purpose and actions:** Confirm or cancel

### CNF-05 Delete chat

- **Kind:** dialog
- **Opened from:** Chat history → delete
- **Source:** `insights/AiChatSheet.kt:766`, in `AiChatBottomSheet`
- **Purpose and actions:** Confirm or cancel

### CNF-06 Delete budget

- **Kind:** dialog
- **Opened from:** Budget → delete
- **Source:** `planning/PlanningScreen.kt:507`, in `PlanningScreen`
- **Purpose and actions:** Confirm or cancel

### CNF-07 Remove credit card

- **Kind:** dialog
- **Opened from:** Card → remove
- **Source:** `planning/PlanningScreen.kt:515`, in `PlanningScreen`
- **Purpose and actions:** Archive

### CNF-08 Remove loan

- **Kind:** dialog
- **Opened from:** Loan → remove
- **Source:** `planning/PlanningScreen.kt:523`, in `PlanningScreen`
- **Purpose and actions:** Archive

### CNF-09 Delete goal

- **Kind:** dialog
- **Opened from:** Goal → delete
- **Source:** `planning/PlanningScreen.kt:531`, in `PlanningScreen`
- **Purpose and actions:** Archive

### CNF-10 Remove bill

- **Kind:** dialog
- **Opened from:** Bill → remove
- **Source:** `planning/PlanningScreen.kt:539`, in `PlanningScreen`
- **Purpose and actions:** Stop tracking

### CNF-11 Remove account

- **Kind:** dialog
- **Opened from:** Account → archive
- **Source:** `settings/SettingsScreen.kt:508`, in `SettingsScreen`
- **Purpose and actions:** Archive; entries stay

### CNF-12 Delete salary record

- **Kind:** dialog
- **Opened from:** Salary record → delete
- **Source:** `settings/SettingsScreen.kt:1446`, in `SettingsDetailPane`
- **Purpose and actions:** Confirm or cancel

### CNF-13 Turn off screenshot protection

- **Kind:** dialog
- **Opened from:** Security → screenshots
- **Source:** `settings/SettingsScreen.kt:1897`, in `SettingsDetailPane`
- **Purpose and actions:** What others could then capture

### CNF-14 Disconnect an app

- **Kind:** dialog
- **Opened from:** Connected app → disconnect
- **Source:** `settings/ConnectedAppsSection.kt:178`, in `ConnectedAppCard`
- **Purpose and actions:** What is removed from the phone

## Insights

*Data and engines: Transactions, accounts, cards, loans, investments, salary; analytics, tax, career and investment engines.*

### INS-01 Overview

- **Kind:** screen
- **Opened from:** Insights → Overview
- **Source:** `insights/InsightsScreen.kt:361`, in `OverviewTab`
- **Purpose and actions:** Six-month cash flow, comparison with last month, daily spending, payment methods, year in review, exports
- **States and checks:** No trends yet

### INS-02 Category breakdown

- **Kind:** screen
- **Opened from:** Insights → Categories
- **Source:** `insights/InsightsScreen.kt:530`, in `CategoriesBreakdownTab`
- **Purpose and actions:** Share and amount per category
- **States and checks:** No expenses

### INS-03 Net worth and investments

- **Kind:** screen
- **Opened from:** Insights → Net Worth
- **Source:** `insights/InsightsInvestmentsAndTax.kt:91`, in `NetWorthAndInvestmentsTab`
- **Purpose and actions:** Assets and debts, EPF holdings with add, edit, delete, bank interest estimates, trend, three-month forecast
- **States and checks:** No EPF holding

### INS-04 Tax planner

- **Kind:** screen
- **Opened from:** Insights → Tax
- **Source:** `insights/InsightsInvestmentsAndTax.kt:495`, in `TaxRegimeTab`
- **Purpose and actions:** Old and new regime side by side, deductions against their caps, full breakdown, edit inputs
- **States and checks:** No salary yet, rebate applies, hidden amounts

### INS-05 Career, CTC and EPFO

- **Kind:** screen
- **Opened from:** Insights → Career
- **Source:** `insights/InsightsCareerTab.kt:89`, in `CareerGrowthTab`
- **Purpose and actions:** CTC split, bank credit against CTC chart, EPFO corpus and passbook, projections, pay timeline; import passbook PDF
- **States and checks:** No salary, no passbook, estimated PF, hidden amounts

### INS-06 Financial health

- **Kind:** screen
- **Opened from:** Insights → Health
- **Source:** `insights/InsightsScreen.kt:601`, in `HealthTab`
- **Purpose and actions:** Score and weighted measures
- **States and checks:** No salary record: uses credited income

### INS-07 EPFO holding form

- **Kind:** dialog
- **Opened from:** Net worth → Add or edit
- **Source:** `insights/InsightsInvestmentsAndTax.kt:376`, in `AddEditInvestmentDialog`
- **Purpose and actions:** Name, institution, corpus, rate, own and employer monthly amounts
- **States and checks:** Invalid amounts

### INS-08 Savings interest rate

- **Kind:** dialog
- **Opened from:** Net worth → interest row
- **Source:** `insights/InsightsInvestmentsAndTax.kt:320`, in `NetWorthAndInvestmentsTab`
- **Purpose and actions:** Yearly rate per account
- **States and checks:** Invalid rate

### INS-09 Tax inputs

- **Kind:** dialog
- **Opened from:** Tax → Edit
- **Source:** `insights/InsightsInvestmentsAndTax.kt:745`, in `EditTaxDeclarationsDialog`
- **Purpose and actions:** Regime, income override, 80C, 80CCD(1B), 80D, 24(b), senior citizen
- **States and checks:** Blank income uses salary

### INS-10 Export menu

- **Kind:** picker
- **Opened from:** Insights → Overview → Export
- **Source:** `insights/InsightsScreen.kt:508`, in `OverviewTab`
- **Purpose and actions:** Monthly PDF, annual PDF, CSV, JSON, share summary
- **States and checks:** Could not write the file

## AI

*Data and engines: Summaries of the above; the provider whose key the user saved.*

### AIC-01 AI chat

- **Kind:** sheet
- **Opened from:** AI button on any tab
- **Source:** `insights/AiChatSheet.kt:178`, in `AiChatBottomSheet`
- **Purpose and actions:** Ask; attach camera photo, photo, file or Splitup balances; copy, retry, edit, delete a turn; apply or dismiss a proposed change; settings
- **States and checks:** No key, empty with suggestions, reading attachment, thinking, answer, answer with a proposed change, failed

### AIC-02 Chat history drawer

- **Kind:** sheet
- **Opened from:** AI chat → menu
- **Source:** `insights/AiChatSheet.kt:799`, in `AiChatHistoryDrawer`
- **Purpose and actions:** Search, open and delete earlier chats; new chat
- **States and checks:** No chats, no match

## Planning

*Data and engines: Budgets, cards, loans, goals, recurring bills, transactions; planning, loan and credit score engines.*

### PLN-01 Budgets

- **Kind:** screen
- **Opened from:** Planning → Budgets
- **Source:** `planning/PlanningScreen.kt:556`, in `BudgetsTab`
- **Purpose and actions:** Safe to spend, money set aside in budgets, each budget; add, delete
- **States and checks:** No budgets, near and over the limit, rollover

### PLN-02 Credit cards

- **Kind:** screen
- **Opened from:** Planning → Cards
- **Source:** `planning/PlanningScreen.kt:644`, in `CardsTab`
- **Purpose and actions:** Outstanding, limit used, bill, minimum, unbilled, EMIs on the card; pay, set limit, remove
- **States and checks:** No cards, bill not received yet, paid, due soon

### PLN-03 Loans and EMIs

- **Kind:** screen
- **Opened from:** Planning → Loans
- **Source:** `planning/PlanningScreen.kt:945`, in `LoansTab`
- **Purpose and actions:** Outstanding, EMI, interest left, progress; history, edit, simulator, remove
- **States and checks:** No loans; EMI found in SMS with unknown tenure; card EMI; verified or estimated balance

### PLN-04 Savings goals

- **Kind:** screen
- **Opened from:** Planning → Goals
- **Source:** `planning/PlanningScreen.kt:1127`, in `GoalsTab`
- **Purpose and actions:** Progress, target date; contribute, simulator, delete
- **States and checks:** No goals, completed

### PLN-05 Recurring bills

- **Kind:** screen
- **Opened from:** Planning → Bills
- **Source:** `planning/PlanningScreen.kt:1220`, in `RecurringTab`
- **Purpose and actions:** Bills this and next month; link a payment, skip, pause, resume, remove; detected subscriptions; price rises
- **States and checks:** Nothing due, overdue, estimate, to confirm, paused

### PLN-06 Calendar

- **Kind:** screen
- **Opened from:** Planning → Calendar
- **Source:** `planning/PlanningScreen.kt:1378`, in `CalendarTab`
- **Purpose and actions:** Month with spending heat and due marks; tap a day for its entries and bills
- **States and checks:** No events

### PLN-07 Budget form

- **Kind:** sheet
- **Opened from:** Budgets → New
- **Source:** `planning/PlanningDialogs.kt:144`, in `CreateBudgetSheet`
- **Purpose and actions:** Name, limit, period, category or all, rollover, alert levels
- **States and checks:** Field errors

### PLN-08 Credit card form

- **Kind:** sheet
- **Opened from:** Cards → Add
- **Source:** `planning/PlanningDialogs.kt:262`, in `CreateCreditCardSheet`
- **Purpose and actions:** Bank, nickname, last four digits, limit, statement balance, billing and due day
- **States and checks:** Field errors

### PLN-09 Pay a card bill

- **Kind:** sheet
- **Opened from:** Card → Pay card bill
- **Source:** `planning/PlanningSmartSheets.kt:81`, in `SmartPayCardSheet`
- **Purpose and actions:** Choose statement, minimum or full amount; copy it; UPI ID; pay with any UPI app or open CRED, GPay, PhonePe or Paytm; link a payment already made
- **States and checks:** Invalid amount or UPI ID, no UPI app

### PLN-10 Loan form

- **Kind:** sheet
- **Opened from:** Loans → Add or Edit
- **Source:** `planning/PlanningDialogs.kt:458`, in `CreateLoanSheet`
- **Purpose and actions:** Name, lender, type, principal, EMI or rate, tenure, first month, EMIs paid, due day, verified balance, account
- **States and checks:** Rate worked out from the EMI; field errors

### PLN-11 Schedule and prepayment simulator

- **Kind:** sheet
- **Opened from:** Loan → Schedule & prepay
- **Source:** `planning/PlanningDialogs.kt:697`, in `LoanScheduleAndPrepaySheet`
- **Purpose and actions:** Extra per month, lump sum, months and interest saved, full schedule
- **States and checks:** Invalid amounts

### PLN-12 Salary record form

- **Kind:** sheet
- **Opened from:** Salary → Add or edit; Career → Add
- **Source:** `planning/PlanningDialogs.kt:786`, in `CreateSalarySheet`
- **Purpose and actions:** From yearly CTC with fixed share and variable schedule, or from monthly gross; PF, deductions, in-hand
- **States and checks:** Live monthly preview, field errors

### PLN-13 Goal form

- **Kind:** sheet
- **Opened from:** Goals → New
- **Source:** `planning/PlanningDialogs.kt:1110`, in `CreateGoalSheet`
- **Purpose and actions:** Name, target, months
- **States and checks:** Field errors

### PLN-14 Goal contribution

- **Kind:** sheet
- **Opened from:** Goal → Contribute
- **Source:** `planning/PlanningDialogs.kt:1190`, in `GoalContributionSheet`
- **Purpose and actions:** Amount, account, note
- **States and checks:** Invalid amount

### PLN-15 Goal simulator

- **Kind:** dialog
- **Opened from:** Goal → Odds · Loan
- **Source:** `planning/PlanningP1Sheets.kt:164`, in `GoalPlannerDialog`
- **Purpose and actions:** Chance of reaching the goal from 1,000 runs; saving compared with a loan
- **States and checks:** Hidden amounts

### PLN-16 Recurring bill form

- **Kind:** sheet
- **Opened from:** Bills → Add
- **Source:** `planning/PlanningDialogs.kt:1253`, in `CreateRecurringSheet`
- **Purpose and actions:** Title, amount, due day, frequency, account
- **States and checks:** Field errors

### PLN-17 Which payment was this?

- **Kind:** sheet
- **Opened from:** Bill, EMI or card → Link
- **Source:** `planning/PlanningDialogs.kt:1361`, in `PickPaymentTransactionSheet`
- **Purpose and actions:** Choose the real bank entry that paid it; choose the EMI number
- **States and checks:** No entries, amount matches, already linked

### PLN-18 Loan payment history

- **Kind:** sheet
- **Opened from:** Loan → Payment history
- **Source:** `planning/PlanningDialogs.kt:1554`, in `LoanHistorySheet`
- **Purpose and actions:** Paid so far; next, coming, missing match, paid and start; unlink a payment
- **States and checks:** Closed, no linked payment

### PLN-19 Bill history

- **Kind:** sheet
- **Opened from:** Bill → History
- **Source:** `planning/PlanningSmartSheets.kt:258`, in `RecurringHistorySheet`
- **Purpose and actions:** Matching payments; skip, pause or resume
- **States and checks:** No payments

### PLN-20 Credit score

- **Kind:** sheet
- **Opened from:** Cards → Credit score
- **Source:** `planning/CreditScoreSheet.kt:128`, in `CreditScoreDetailSheet`
- **Purpose and actions:** Score and band, trend, pay-down simulator, factors, history; log or import PDF; delete
- **States and checks:** No score, PDF without a score

### PLN-21 Log a credit score

- **Kind:** dialog
- **Opened from:** Credit score → Log score
- **Source:** `planning/CreditScoreSheet.kt:304`, in `CreditScoreDetailSheet`
- **Purpose and actions:** Bureau and score, 300 to 900
- **States and checks:** Out of range

### PLN-22 Set credit limit

- **Kind:** dialog
- **Opened from:** Card → Set credit limit
- **Source:** `planning/PlanningScreen.kt:443`, in `PlanningScreen`
- **Purpose and actions:** Limit
- **States and checks:** Invalid amount

### PLN-23 Rename a card EMI

- **Kind:** dialog
- **Opened from:** Card EMI → Rename
- **Source:** `planning/PlanningScreen.kt:457`, in `PlanningScreen`
- **Purpose and actions:** Name

## Settings

*Data and engines: Preferences and the records of the area.*

### SET-01 Settings overview

- **Kind:** screen
- **Opened from:** Settings tab
- **Source:** `settings/SettingsScreen.kt:786`, in `SettingsOverviewPane`
- **Purpose and actions:** Google sign-in, search, a row with live status for each of the 13 areas
- **States and checks:** Signed in or out, no search match

### SET-02 Bank accounts

- **Kind:** screen
- **Opened from:** Settings → Accounts & Cards → Bank accounts
- **Source:** `settings/SettingsScreen.kt:1325`, in `SettingsDetailPane`
- **Purpose and actions:** Balances and where they come from; scan SMS; check balance with the bank, a UPI app or *99#; archive
- **States and checks:** No accounts, from SMS, set earlier

### SET-03 Cards in Accounts & Cards

- **Kind:** screen
- **Opened from:** Settings → Accounts & Cards → Credit cards
- **Source:** `settings/SettingsScreen.kt:2264`, in `CardSummaryRow`
- **Purpose and actions:** Total limit used, each card, next statement; latest statement, history, remove
- **States and checks:** No cards, paid, blocked by EMI

### SET-04 Salary records and monthly pay

- **Kind:** screen
- **Opened from:** Settings → Salary & Income → Salary
- **Source:** `settings/SettingsScreen.kt:2647`, in `MonthlyPaySection`
- **Purpose and actions:** Salary records; payslip against bank credit per month; sync slips from Drive; edit, delete
- **States and checks:** Nothing yet, not credited, matches, more or less than slip

### SET-05 Provident fund

- **Kind:** screen
- **Opened from:** Settings → Salary & Income → PF
- **Source:** `settings/SettingsScreen.kt:2554`, in `PfPanel`
- **Purpose and actions:** Balance, monthly amount, contributions confirmed by EPFO SMS, withdrawals; missed call
- **States and checks:** No SMS, less or more than expected, no withdrawals

### SET-06 Insurance vault

- **Kind:** screen
- **Opened from:** Settings → Insurance Vault
- **Source:** `settings/InsuranceVaultSection.kt:75`, in `InsuranceVaultSection`
- **Purpose and actions:** Health cover total, premiums, renewals; add, import PDF, edit, delete, call the helpline
- **States and checks:** No policies, reading PDF, renewing soon

### SET-07 Gmail statements

- **Kind:** screen
- **Opened from:** Settings → Gmail Statements
- **Source:** `settings/SettingsScreen.kt:1466`, in `SettingsDetailPane`
- **Purpose and actions:** Connect, sync, disconnect; unlock details; card alerts; a password recipe for each bank
- **States and checks:** Not connected, connected, syncing, locked PDF, ready

### SET-08 Appearance and motion

- **Kind:** screen
- **Opened from:** Settings → Appearance & Motion
- **Source:** `settings/SettingsScreen.kt:921`, in `SettingsOverviewPane`
- **Purpose and actions:** System, light or dark; wallpaper colours; haptics; four palettes; font
- **States and checks:** Palette inactive while wallpaper colours are on

### SET-09 AI assistant settings

- **Kind:** screen
- **Opened from:** Settings → AI Assistant
- **Source:** `settings/SettingsScreen.kt:1646`, in `SettingsDetailPane`
- **Purpose and actions:** What is read automatically; status of the private AI; open key setup
- **States and checks:** Off, on, fallback keys

### SET-10 Connected apps

- **Kind:** screen
- **Opened from:** Settings → Connected apps
- **Source:** `settings/ConnectedAppsSection.kt:87`, in `ConnectedAppsSection`
- **Purpose and actions:** Splitup balances by person and group; other MCP apps with read-only items; sync, disconnect
- **States and checks:** Not connected, syncing, no balances, unreadable, hidden items

### SET-11 Local MCP server

- **Kind:** screen
- **Opened from:** Connected apps, first card
- **Source:** `settings/LocalMcpServerCard.kt:53`, in `LocalMcpServerCard`
- **Purpose and actions:** Turn the read-only server on or off; what it shares; address, token and config to copy; new token
- **States and checks:** Stopped, listening with call count, token hidden or shown

### SET-12 Import and export

- **Kind:** screen
- **Opened from:** Settings → Import & Export
- **Source:** `settings/SettingsScreen.kt:1682`, in `SettingsDetailPane`
- **Purpose and actions:** Import CSV, export CSV, export JSON
- **States and checks:** Failed, nothing found

### SET-13 Security and backups

- **Kind:** screen
- **Opened from:** Settings → Security & Backups
- **Source:** `settings/SettingsScreen.kt:1756`, in `SettingsDetailPane`
- **Purpose and actions:** PIN, decoy PIN, fingerprint, screenshots; Drive backup now or daily, passphrase, restore; offline backup file and restore
- **States and checks:** No fingerprint enrolled, no PIN, never backed up, signed out

### SET-14 Reminders

- **Kind:** screen
- **Opened from:** Settings → Reminders
- **Source:** `settings/SettingsScreen.kt:2079`, in `SettingsDetailPane`
- **Purpose and actions:** Nine switches, low-balance limit, test notifications
- **States and checks:** Notifications blocked

### SET-15 Automatic sync

- **Kind:** screen
- **Opened from:** Settings → Automatic sync
- **Source:** `settings/AutomaticSyncSection.kt:55`, in `AutomaticSyncSection`
- **Purpose and actions:** Gmail, reminders and Drive backup: on or off, time, last result, run now
- **States and checks:** Off, next run, queued for Wi-Fi, running, not set up

### SET-16 Permissions

- **Kind:** screen
- **Opened from:** Settings → Permissions
- **Source:** `settings/SettingsScreen.kt:1948`, in `SettingsDetailPane`
- **Purpose and actions:** SMS, notifications, payment-app notifications, Gmail, WhatsApp balance replies; Android settings
- **States and checks:** Each allowed or not, WhatsApp needs notification access

### SET-17 About and version history

- **Kind:** screen
- **Opened from:** Settings → About
- **Source:** `settings/SettingsScreen.kt:2034`, in `SettingsDetailPane`
- **Purpose and actions:** Version, privacy facts, update check and install, past releases, GitHub
- **States and checks:** Checking, up to date, update found, cannot check

### SET-18 AI keys and sharing

- **Kind:** sheet
- **Opened from:** AI settings → Private AI; chat → settings
- **Source:** `settings/SettingsDialogs.kt:108`, in `ByokAiConfigSheet`
- **Purpose and actions:** Assistant on or off; key for each of six providers; order; consent and three sharing switches; wipe all keys
- **States and checks:** No key, saved, asked first, fallback, no consent, custom address

### SET-19 Card statement

- **Kind:** sheet
- **Opened from:** Card → Latest statement
- **Source:** `settings/CardStatementsSheets.kt:68`, in `CardStatementDetailSheet`
- **Purpose and actions:** Total, minimum, dates, limit, EMI plans
- **States and checks:** Due soon, overdue

### SET-20 Card statement history

- **Kind:** sheet
- **Opened from:** Card → Statement history
- **Source:** `settings/CardStatementsSheets.kt:179`, in `CardStatementHistorySheet`
- **Purpose and actions:** Count, monthly average, highest, chart, list
- **States and checks:** No statements

### SET-21 Payslip viewer

- **Kind:** dialog
- **Opened from:** Monthly pay → a slip
- **Source:** `settings/SettingsScreen.kt:2744`, in `SlipViewer`
- **Purpose and actions:** Read the PDF on the phone
- **States and checks:** Cannot open

### SET-22 Backup passphrase

- **Kind:** dialog
- **Opened from:** Drive or offline backup and restore
- **Source:** `settings/SettingsDialogs.kt:359`, in `PassphraseDialog`
- **Purpose and actions:** Choose and confirm, or enter, a passphrase
- **States and checks:** Too short, does not match, wrong

### SET-23 Set app PIN

- **Kind:** dialog
- **Opened from:** Security → app lock PIN
- **Source:** `settings/SettingsDialogs.kt:437`, in `SetPinDialog`
- **Purpose and actions:** Choose, repeat, turn off
- **States and checks:** PINs do not match

### SET-24 Set decoy PIN

- **Kind:** dialog
- **Opened from:** Security → decoy PIN
- **Source:** `settings/SettingsScreen.kt:586`, in `SettingsScreen`
- **Purpose and actions:** Choose, repeat, remove
- **States and checks:** Same as the real PIN, no app PIN yet

### SET-25 Statement unlock details

- **Kind:** dialog
- **Opened from:** Gmail statements → PDF Unlock Identity
- **Source:** `settings/SettingsScreen.kt:615`, in `SettingsScreen`
- **Purpose and actions:** Name as on the card and date of birth, kept encrypted
- **States and checks:** Nothing saved yet

### SET-26 Date of birth

- **Kind:** picker
- **Opened from:** Statement unlock details → date
- **Source:** `settings/SettingsScreen.kt:666`, in `SettingsScreen`
- **Purpose and actions:** Pick a date

### SET-27 Statement password recipe

- **Kind:** dialog
- **Opened from:** Gmail statements → a bank
- **Source:** `settings/SettingsScreen.kt:706`, in `SettingsScreen`
- **Purpose and actions:** Card or account; build the pattern from tokens; preview
- **States and checks:** Empty, no identity, preview

### SET-28 Check balance with the bank

- **Kind:** dialog
- **Opened from:** Bank account → refresh
- **Source:** `settings/SettingsScreen.kt:1022`, in `SettingsDetailPane`
- **Purpose and actions:** Explains WhatsApp, SMS or missed call and checks left, then hands over
- **States and checks:** Each method

### SET-29 Balance check limit reached

- **Kind:** dialog
- **Opened from:** Bank account → refresh
- **Source:** `settings/SettingsScreen.kt:1014`, in `SettingsDetailPane`
- **Purpose and actions:** When the next check is possible

### SET-30 Low-balance limit

- **Kind:** dialog
- **Opened from:** Reminders → Custom
- **Source:** `settings/SettingsScreen.kt:2136`, in `SettingsDetailPane`
- **Purpose and actions:** Amount
- **States and checks:** Invalid amount

### SET-31 Daily run time

- **Kind:** dialog
- **Opened from:** Automatic sync → time
- **Source:** `settings/AutomaticSyncSection.kt:167`, in `TimeDialog`
- **Purpose and actions:** Pick a time

### SET-32 Add an MCP app

- **Kind:** dialog
- **Opened from:** Connected apps → +
- **Source:** `settings/ConnectedAppsSection.kt:253`, in `AddMcpDialog`
- **Purpose and actions:** Link and token, with a trust warning
- **States and checks:** Connecting, failed

### SET-33 MCP item result

- **Kind:** dialog
- **Opened from:** Connected app → an item
- **Source:** `settings/ConnectedAppsSection.kt:240`, in `McpServerCard`
- **Purpose and actions:** Read the returned text
- **States and checks:** Loading, failed

### SET-34 Insurance policy form

- **Kind:** dialog
- **Opened from:** Insurance → Add, Edit or after a PDF
- **Source:** `settings/InsuranceVaultSection.kt:291`, in `InsurancePolicyEditorDialog`
- **Purpose and actions:** Type, insurer, policy, number, cover, premium, renewal, helpline, members, exclusions
- **States and checks:** No insurer, wrong date, filled from a PDF

## System

*Data and engines: None.*

### SYS-01 File picker and save dialog

- **Kind:** system
- **Opened from:** Import, export, backup, PDF buttons
- **Source:** `settings/SettingsScreen.kt:307`, in `SettingsScreen`
- **Purpose and actions:** Choose or create a file
- **States and checks:** Cancelled

### SYS-02 Photo picker and camera

- **Kind:** system
- **Opened from:** AI chat; receipt
- **Source:** `insights/AiChatSheet.kt:249`, in `AiChatBottomSheet`
- **Purpose and actions:** Choose or take a photo
- **States and checks:** No camera app

### SYS-03 Google sign-in and consent

- **Kind:** system
- **Opened from:** Sign in, Gmail, Drive
- **Source:** `settings/SettingsScreen.kt:253`, in `SettingsScreen`
- **Purpose and actions:** Choose an account, allow access
- **States and checks:** Cancelled, failed

### SYS-04 Android permission prompts

- **Kind:** system
- **Opened from:** First use; Settings → Permissions
- **Source:** `settings/SettingsScreen.kt:1937`, in `SettingsDetailPane`
- **Purpose and actions:** Allow or refuse
- **States and checks:** Refused, no longer asked

### SYS-05 Fingerprint prompt

- **Kind:** system
- **Opened from:** App lock, turning fingerprint on
- **Source:** `MainActivity.kt:215`, in `MainActivity`
- **Purpose and actions:** Scan or cancel
- **States and checks:** Not recognised, cancelled

### SYS-06 App chooser, share sheet and UPI apps

- **Kind:** system
- **Opened from:** Pay with UPI, share a summary
- **Source:** `planning/PlanningSmartSheets.kt:194`, in `SmartPayCardSheet`
- **Purpose and actions:** Choose an app
- **States and checks:** No app

### SYS-07 Dialler and WhatsApp

- **Kind:** system
- **Opened from:** Balance check, EPFO, helpline
- **Source:** `settings/SettingsScreen.kt:2500`, in `openBalanceWhatsApp`
- **Purpose and actions:** Call or send a prepared message
- **States and checks:** App missing

### SYS-08 Android settings and installer

- **Kind:** system
- **Opened from:** Permissions, updates
- **Source:** `settings/SettingsScreen.kt:1943`, in `SettingsDetailPane`
- **Purpose and actions:** App settings, notification access, install
- **States and checks:** Installing not allowed

### SYS-09 Reminder notifications

- **Kind:** system
- **Opened from:** Daily check, bank fees
- **Source:** `platform/notifications/AlertNotificationHelper.kt:82`, in `top level`
- **Purpose and actions:** Tap to open the matching tab
- **States and checks:** Notifications refused, amounts hidden

## Not counted

| Item | Why |
|---|---|
| Parser test bench (`settings/SettingsScreen.kt`) | In the code, but nothing opens it: its callback is never called. The same is true today |
| `PayCardBillSheet` (`planning/PlanningDialogs.kt`) | Never used; replaced by PLN-09 before the redesign |
| Safe to spend, money set aside in budgets, detected subscriptions, price rises, credit score card, WhatsApp banking | Parts of their page, listed there |
| Dropdowns, swipe actions, snackbars, chart tooltips | Shared components |

## Screens that are newer than the original app

Onboarding and guides, privacy pages, the payslip library, EPF forms, income sources, salary reconciliation, the backup and restore pages, import checks, duplicate review, storage and deletion, opportunities, recovery of removed entries, the database problem page and the SMS explanation. They were added from 2026-12-29 and aren't part of this inventory.
