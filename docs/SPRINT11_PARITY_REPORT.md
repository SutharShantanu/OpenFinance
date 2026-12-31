# Sprint 11: Stitch parity, visual checks and accessibility

2026-12-31. Branch `stitch_revamp`, debug build, Android emulator 1080×2400, sample data only. This is a UI and quality milestone, not a release certification.

## Result

| | Before | After |
|---|---:|---:|
| Implemented and visually verified | 150 | 197 |
| Implemented but not visually verified | 2 | 0 |
| Partially implemented | 47 | 2 |
| Missing | 0 | 0 |
| Not applicable | 5 | 5 |
| Tests | 334 | 355 |
| Lint errors / warnings / hints | 2 / 109 / 17 | 0 / 105 / 14 |

The target was 199. Two screens stay partial, because finishing them needs a decision first:

- `add_edit_reminder`: Bills have a reminder in their form, and other reminders are switches. A free one-off reminder needs a new kind of record in the database and in backups, which needs approval first.
- `select_import_file`: The import page opens Android's file picker. A list of files found in Downloads needs access to all files, which the app does not ask for; that needs approval first.

Each verified screen is compared with its Stitch image in [stitch_audit/sprint11_parity](stitch_audit/sprint11_parity/), as Stitch, light, dark. An older and a newer page side by side: [before_after_security.png](stitch_audit/sprint11_parity/before_after_security.png).

## Figures and rules that changed

| Change | Why |
|---|---|
| Money lent, borrowed, settled and PF withdrawals no longer count in the daily, category and payment breakdowns | The cash flow total already left them out, so the parts did not add up to the whole |
| Net worth history is worked back from the current month | An earlier month could show today's net worth |
| Budget notifications count split payments the way the budget page does | Notification and page could show different percentages |
| Reminder descriptions in Settings say what the app does | They named levels and days it does not use |
| Saving a loan keeps its status | Editing a foreclosed loan made it active again |

Nothing else about balances changed. No database change: schema 11, no migration. Backup format unchanged.

## Security problems found and fixed

| Problem | Fix |
|---|---|
| The app stayed open after Android closed and restored it | A new process always asks for the PIN |
| Rotation or a restart in a decoy session could show the real records | The decoy session ends or stays a decoy |
| Content could appear before the lock setting was read | Nothing is drawn until then |
| Setting a PIN locked the user out at once | The app stays open until it is left |
| Fingerprint unlock came back by itself with a new PIN after the lock had been removed | Removing the PIN turns it off |

## Emulator checks

| Check | Result |
|---|---|
| PIN: different second entry, wrong PIN, five wrong PINs give a 30 s lockout, the right PIN is refused during it | PASS |
| Lock after 34 s away, not after 6 s; always after the process ends | PASS |
| Decoy PIN: must differ, opens other records, survives rotation, locked after the process ends | PASS |
| Fingerprint: turn on, unlock, wrong finger, cancel to PIN | PASS |
| Forgotten PIN: cancelled check stays locked; a passed check removes the PIN and keeps the records | PASS |
| PIN digits in the log | None found |
| Update over the Sprint 10 build with PIN and decoy set: both work, same figures | PASS |
| Repayment to an account: open amount falls, balance rises, no income | PASS, also a test |
| Card payment is a transfer and lowers the card balance | Test |
| Salary credit matching | Seen in both themes up to the confirmation; the saved match was not looked at |

### Backup reminder

| Check | Result |
|---|---|
| Notifications refused: nothing shown and nothing marked as shown | PASS |
| Allowed afterwards: shown once, not again on a second run | PASS |
| Every 7 days and every 30 days on; off gives none | PASS |
| Restart of the phone: the missed run follows without opening the app, next run at 9:00 | PASS |
| Time zone changed | FAILED, then fixed: the daily time kept the old zone. It now moves, seen with New York |
| Tap: PIN first, then Backup & data | PASS |
| Hidden amounts | PASS |
| No backup is made by a reminder | PASS, history stayed empty |
| Backup finished before the reminder | Unit test only |
| Permission taken away while the app is in use | NOT TESTED; the refused state was |

If Android has folded several notifications into a group, tapping the group opens Home. That is Android's doing.

### TalkBack

A real spoken walk was possible this time, with touches sent as emulator hardware input and the speech read from TalkBack's log. The earlier attempt failed because the test tool suspends accessibility services.

Walked: record lending with its error message, billing, EMI details, budget alerts, net worth, cash flow, spending, lock preferences, PIN keypad, help, introduction, privacy, checklist, export options. Order, names, roles and amounts are right. Fixed: titles of forms and of sections were not headings, and the number on Activity was read without its meaning. The other screens were not walked, and nobody who uses TalkBack daily has tried it.

### Other accessibility

| Check | Result |
|---|---|
| 175% text | Planning forms and pages, seven Insights pages, security. Fixed: a cut-off button label |
| Every new page at 100% and 175%: names and 48dp height of controls | UI tests |
| Keyboard only | Record lending form: Tab reaches every field and button in order |
| Tablet 2560×1600 | Net worth, money lent, a form and the PIN page. Usable; phone layouts stretch across the width |

## Known issues

- No lock while the app lies idle on screen.
- File pickers and sign-ins get 30 seconds before the lock, also with "Immediately".
- "At most once a week" for the backup reminder follows calendar weeks, so two can come a few days apart.
- Lending money does not lower an account by itself; the form says so.
- Tax, Career, the EPF entry form, the goal simulator and the payment picker keep the older layout.
- Light images are missing for `create_app_pin` and `biometric_setup`, and a dark one for `record_lending_or_borrowing` at normal text size.

## Replaced code

The old Insights tabs, chart file, PIN dialog and IOU dialogs were replaced by the new pages. Their functions remain. No test was removed. One test expected the old title "Cash flow & reports" and now expects "Reports & exports".

## Screens

| Stitch screen | Compose | Path | Light | Dark | Differences |
|---|---|---|---|---|---|
| `cash_flow_overview` | InsightsPages.kt | Insights → Full analysis | Yes | Yes | Bars show the monthly surplus |
| `cash_flow_history` | InsightsPages.kt | Insights → Cash flow → History | Yes | Yes | Months before the first record are left out |
| `cash_flow_details` | InsightsPages.kt | Insights → Cash flow → a month | Yes | Yes | Shows what was left out of both sides |
| `spending_overview` | InsightsPages.kt | Insights → Spending | Yes | Yes | Recurring is measured from past months; light image is from before a wording fix |
| `category_breakdown` | InsightsPages.kt | Insights → Spending → Category breakdown | Yes | Yes | none found |
| `category_spending_details` | InsightsPages.kt | Insights → a category | Yes | Yes | none found |
| `merchant_analysis` | InsightsPages.kt | Insights → Spending → Merchant analysis | Yes | Yes | none found |
| `top_unusual_spending` | InsightsPages.kt | Insights → Spending → Top & unusual | Yes | Yes | Names the average it compares with |
| `savings_analytics` | InsightsPages.kt | Insights → Savings analytics | Yes | Yes | Goals are marked as not added to net worth |
| `net_worth_overview` | WealthPages.kt | Insights → Total net worth | Yes | Yes | History is worked back from income and spending; the page says so |
| `net_worth_history` | WealthPages.kt | Insights → Net worth → History | Yes | Yes | Starts at the first record, no invented months |
| `asset_liability_breakdown` | WealthPages.kt (AssetsPage) | Insights → Net worth → Inspect assets | Yes | Yes | none found |
| `asset_liability_details` | WealthPages.kt (HoldingPage) | Insights → Assets & liabilities → a holding | Yes | Yes | Holdings are entered by hand, so there is no broker or live price. The form to edit one is in the older layout |
| `financial_health_overview` | WealthPages.kt | Insights → Financial health | Yes | Yes | Weights are the app's own |
| `financial_health_details` | WealthPages.kt | Insights → Financial health → Full breakdown | Yes | Yes | Weights are the app's own |
| `debt_commitments` | WealthPages.kt | Insights → Debt & commitments | Yes | Yes | none found |
| `credit_utilization_analysis` | WealthPages.kt | Insights → Debt → Credit utilization | Yes | Yes | none found |
| `loan_repayment_analysis` | WealthPages.kt | Insights → Debt → Repayment | Yes | Yes | none found |
| `app_lock_screen` | AppLockOverlay.kt | When the app is locked | Yes | Yes | Digits come from the phone's keyboard, not a drawn keypad; dark image has the fingerprint button |
| `create_app_pin` | SecurityPages.kt (PinSetupPage) | Settings → Security & Backups → App lock preferences → Require PIN | No | Yes | 4 digits only; light theme seen on the confirm step of the same page |
| `confirm_app_pin` | SecurityPages.kt (PinSetupPage) | Settings → Security & Backups → App lock preferences → Require PIN → Continue | Yes | Yes | none found |
| `app_lock_preferences` | SecurityPages.kt | Settings → Security & Backups → App lock preferences | Yes | Yes | Decoy PIN and recovery rows kept |
| `automatic_lock_settings` | SecurityPages.kt | Settings → Security & Backups → App lock preferences → Automatic lock timing | Yes | Yes | Time away from the app only. No lock while idle on screen, which would throw away an open form |
| `biometric_setup` | SecurityPages.kt | Settings → Security & Backups → App lock preferences → Fingerprint unlock | No | Yes | Light theme not captured |
| `authentication_recovery` | SecurityPages.kt | Settings → Security & Backups → App lock preferences → Authentication recovery | Yes | Yes | Lists only ways that exist |
| `notification_privacy_settings` | SecurityPages.kt | Settings → Security & Backups → Notification privacy | Yes | Yes | Two choices; hiding whole notifications is Android's setting |
| `recovery_information` | BackupPages.kt (RecoveryInfoPage) | Settings → Security & Backups → Lost backup passphrase | Yes | Yes | none found |
| `add_edit_card` | PlanningForms.kt | Planning → Cards → Edit | Yes | Yes | Current statement balance added when a card is new |
| `add_edit_loan` | PlanningForms.kt | Planning → Loans → Edit | Yes | Yes | Keeps all earlier fields: type, rate type, EMIs paid, lender balance, account |
| `create_edit_budget` | PlanningForms.kt | Planning → Budgets → New Budget | Yes | Yes | Belongs to a month, so no start date. Four alert levels instead of 80% and 100% |
| `create_edit_goal` | PlanningForms.kt | Planning → Goals → Edit | Yes | Yes | Savings so far are added as a contribution, not in this form |
| `add_contribution` | PlanningForms.kt | Planning → a goal → Add contribution | Yes | Yes | none found |
| `add_edit_recurring_payment` | PlanningForms.kt | Planning → Bills → Add Bill | Yes | Yes | none found |
| `card_activity_payments` | PlanningPages.kt (CardActivityPage) | Planning → a card → Activity & payments | Yes | Yes | none found |
| `card_statements_billing` | PlanningPages.kt (CardBillingPage) | Planning → a card → Statements & billing | Yes | Yes | Opening balance is not known, so it is not shown. Without a bill date there is no period; the light image is from before that change |
| `emi_details` | PlanningPages.kt (EmiDetailsPage) | Planning → a loan → an EMI | Yes | Yes | Links the real bank payment instead of recording a new one |
| `budget_history` | PlanningPages.kt (BudgetHistoryPage) | Planning → Budgets → Budget history | Yes | Yes | Up to 6 months in the chart and 12 in the list; the sample data has one |
| `budget_alerts` | PlanningPages.kt (BudgetAlertsPage) | Planning → Budgets → Budget alerts | Yes | Yes | Levels are set for each budget; phone notifications start at 75% |
| `financial_event_details` | PlanningPages.kt (EventDetailsPage) | Planning → Financial calendar → an event | Yes | Yes | Dates come from bills, cards, loans and salary, so editing happens there |
| `money_lent_borrowed` | IouPages.kt (IousTab) | Planning → Money lent & borrowed | Yes | Yes | A tab of Activity; Settled tab added |
| `person_details` | IouPages.kt | Money lent & borrowed → a person | Yes | Yes | Repayments recorded without an account keep a total only, no dates |
| `record_lending_or_borrowing` | IouPages.kt | Money lent & borrowed → Record lent | Yes | No | Dark theme seen at 175% text only |
| `record_repayment` | IouPages.kt | Person details → Record repayment | Yes | Yes | Account, interest or fee added. A note and date need an account |
| `export_options` | ReportPages.kt | Backup & data → Data export → Records | Yes | Yes | What to include is on the next page |
| `export_progress` | ReportPages.kt (ExportFilePage) | While an export is made | Yes | Yes | No percentage: it takes under a second. Taken from a screen recording with the emulator slowed down |
| `report_preview` | ReportPages.kt (ReportPage) | Backup & data → Financial reports → a report | Yes | Yes | The kind of report is chosen on the page before |
| `salary_credit_matching` | ReconciliationPages.kt (MatchPage) | Salary → Reconciliation → a month | Yes | Yes | Part of the match page; the reason is written out instead of a percentage |

Release checks are separate, in [SPRINT07_RELEASE_READINESS.md](SPRINT07_RELEASE_READINESS.md).
