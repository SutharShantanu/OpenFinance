# Coverage matrix: original screens against Stitch and the current app

*Read-only audit, 2027-01-02. Original app: commit `faefebe` (v1.0.52, 2026-12-28). Current app: `9ecb450` on `stitch_revamp`.*

> **Update, 2027-01-03:** the archive was replaced by one with 224 folders. This report describes the earlier one with 204, all of which are still included. See [the review](STITCH_UPDATE_REVIEW.md).

Two separate questions. **Design:** does the Stitch archive draw this screen? **App:** does the current app show it in the new design?

## Totals

| Design status | Meaning | Count |
|---|---|---|
| MATCHED | An equivalent design exists | 20 |
| PARTIAL | A design exists, but functions or states are missing | 29 |
| CONSOLIDATED | Drawn as part of another design | 6 |
| MISSING | No design | 51 |
| NATIVE | Drawn by Android or another app | 9 |
| DEFERRED | Postponed | 0 |
| UNVERIFIED | Not enough evidence | 0 |
| **Total** |  | 115 |

| App status | Meaning | Count |
|---|---|---|
| IMPLEMENTED AND VERIFIED | New design built; seen in earlier screenshots | 38 |
| IMPLEMENTED, NOT VISUALLY VERIFIED | New design built; not compared with a picture for this entry | 12 |
| PARTIALLY IMPLEMENTED | Mix of new frame and older content | 5 |
| LEGACY UI | Works, in the older look | 51 |
| NOT IMPLEMENTED | Gone | 0 |
| NOT APPLICABLE | Drawn by Android | 9 |
| UNVERIFIED | Not enough evidence | 0 |
| **Total** |  | 115 |

"Implemented and verified" rests on the screenshots of Sprints 8 to 11 in `docs/stitch_audit/`. Where the design is only partial, it covers the part that was drawn. No new screenshots were taken for this audit.

### Design against app

| Design | IMPLEMENTED AND VERIFIED | IMPLEMENTED, NOT VISUALLY VERIFIED | PARTIALLY IMPLEMENTED | LEGACY UI | NOT APPLICABLE | Total |
|---|---|---|---|---|---|---|
| MATCHED | 15 | 5 | 0 | 0 | 0 | 20 |
| PARTIAL | 21 | 1 | 2 | 5 | 0 | 29 |
| CONSOLIDATED | 2 | 1 | 1 | 2 | 0 | 6 |
| MISSING | 0 | 5 | 2 | 44 | 0 | 51 |
| NATIVE | 0 | 0 | 0 | 0 | 9 | 9 |

## Matrix

Stitch names are folder names without `_openfinance`.

### Home

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| HOM-01 | Home dashboard | `home`, `home_dark`, `first_run_home_dashboard` | PARTIAL | Stitch has net worth, cash flow, commitments and recent activity. It has no month change, alerts or sync action, safe to spend, budgets, goals, or debt, loan and lent figures | IMPLEMENTED AND VERIFIED | `home/HomeScreen.kt:87` | REDUCED at `9ecb450`, restored afterwards: Home had lost "savings cover X% of debt", net after debt and the "Includes Splitup" note. The balance widget kept the first two, and Insights, Financial health kept the percentage. Safe to spend, budgets and goals moved to Planning; accounts moved to Accounts |
| HOM-02 | Financial alerts | None | MISSING | No alert centre in the archive; budget_alerts covers budgets only | IMPLEMENTED, NOT VISUALLY VERIFIED | `home/HomeScreen.kt:509` | Same functions |

### Security

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| LCK-01 | App lock screen | `app_lock_screen` | MATCHED | PIN, fingerprint, error and "Forgot PIN?" are all drawn | IMPLEMENTED AND VERIFIED | `ui/AppLockOverlay.kt:94` | Same functions, recovery added |

### Updates

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| UPD-01 | What's new | None | MISSING | No update or release-note design | LEGACY UI | `ui/ReleaseSheets.kt:64` | Same functions (direct build) |
| UPD-02 | Update available | None | MISSING | No update design | LEGACY UI | `ui/ReleaseSheets.kt:108` | Same functions (direct build); the Google Play build has no updater by design |

### Widgets

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| WID-01 | Balance and debt widget | None | MISSING | No widget design | LEGACY UI | `platform/widgets/OpenFinanceWidgets.kt:130` | Same functions |
| WID-02 | Upcoming bills widget | None | MISSING | No widget design | LEGACY UI | `platform/widgets/OpenFinanceWidgets.kt:181` | Same functions |
| WID-03 | This month widget | None | MISSING | No widget design | LEGACY UI | `platform/widgets/OpenFinanceWidgets.kt:219` | Same functions |
| WID-04 | Card due widget | None | MISSING | No widget design | LEGACY UI | `platform/widgets/OpenFinanceWidgets.kt:249` | Same functions |

### Activity

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| ACT-01 | Transactions ledger | `activity`, `transaction_history`, `search_filters` | PARTIAL | Ledger, search, filters, empty and loading states are drawn. Selection mode, AI categorising, tag filter, "Needs category" filter and the split, receipt and warranty marks are not | IMPLEMENTED AND VERIFIED | `activity/ActivityScreen.kt:670` | Same functions |
| ACT-02 | Review queue | `activity`, `transaction_sources`, `duplicate_records_review` | PARTIAL | Stitch has the "awaiting confirmation" banner, source counts and the duplicate page, but not the queue itself | PARTIALLY IMPLEMENTED | `activity/ActivityScreen.kt:998` | Same functions; duplicate review added. The queue cards keep the older look |
| ACT-03 | Categories | `transaction_categories` | PARTIAL | The Stitch page is a picker with "Add custom category"; managing and archiving are not drawn | IMPLEMENTED AND VERIFIED | `activity/ActivityScreen.kt:1208` | Same functions |
| ACT-04 | Learned payee rules | None | MISSING | No rules design | LEGACY UI | `activity/LearnedRulesSection.kt:46` | Same functions |
| ACT-05 | Money lent and borrowed | `money_lent_borrowed`, `person_details` | MATCHED | Totals, filters, partial repayment, due dates and the empty state are drawn | IMPLEMENTED AND VERIFIED | `activity/IouPages.kt:85` | Same functions, person page added |
| ACT-06 | Add or edit an entry | `record_transaction`, `edit_transaction` | PARTIAL | Basic fields, duplicate warning and errors are drawn. Split lines, refund/reversal link, card bill payment, pending, receipt, tags and warranty are not | IMPLEMENTED AND VERIFIED | `ui/components/TransactionEditorDialog.kt:86` | Same functions |
| ACT-07 | Entry details | `transaction_detail` | PARTIAL | Details, source, edit and delete are drawn. Split, receipt, warranty, tags, linked original, net cost and IOU are not | IMPLEMENTED AND VERIFIED | `activity/TransactionDetail.kt:84` | Same functions, duplicate action added |
| ACT-08 | Approve a detected entry | None | MISSING | No approval form in the archive | LEGACY UI | `activity/ActivityScreen.kt:1266` | Same functions |
| ACT-09 | Paste a bank SMS | None | MISSING | Not drawn | LEGACY UI | `activity/ActivityScreen.kt:579` | Same function; opened from Sources |
| ACT-10 | New category | `transaction_categories` | CONSOLIDATED | The Stitch picker holds "Add custom category" inline. Expense or income is not chosen there | LEGACY UI | `activity/ActivityScreen.kt:627` | Same functions |
| ACT-11 | Edit a payee rule | None | MISSING | Not drawn | LEGACY UI | `activity/LearnedRulesSection.kt:181` | Same functions |
| ACT-12 | Record lending or borrowing | `record_lending_or_borrowing` | MATCHED | Every field is drawn | IMPLEMENTED AND VERIFIED | `activity/IouPages.kt:214` | Same functions |
| ACT-13 | Settle with a person | `record_repayment` | MATCHED | Part and full settlement and the limit error are drawn | IMPLEMENTED AND VERIFIED | `activity/IouPages.kt:261` | Same functions, account added |
| ACT-14 | Ledger date range | `search_filters` | CONSOLIDATED | "Custom range" is an option of the Stitch filters; the calendar itself is a Material component | IMPLEMENTED, NOT VISUALLY VERIFIED | `activity/ActivityScreen.kt:395` | Same functions |

### Confirmations

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| CNF-01 | Delete transaction | `transaction_detail` | MATCHED | Drawn on the detail page | IMPLEMENTED AND VERIFIED | `activity/TransactionDetail.kt:243` | Same functions |
| CNF-02 | Remove IOU | `person_details` | MATCHED | Drawn on the person page | IMPLEMENTED, NOT VISUALLY VERIFIED | `activity/ActivityScreen.kt:509` | Same functions |
| CNF-03 | Remove category | None | MISSING | Not drawn | LEGACY UI | `activity/ActivityScreen.kt:548` | Same functions |
| CNF-04 | Remove investment | None | MISSING | Not drawn | LEGACY UI | `insights/InsightsScreen.kt:246` | Same functions |
| CNF-05 | Delete chat | None | MISSING | Not drawn | LEGACY UI | `insights/AiChatSheet.kt:725` | Same functions |
| CNF-06 | Delete budget | None | MISSING | budget_details has no delete | LEGACY UI | `planning/PlanningScreen.kt:598` | Same functions |
| CNF-07 | Remove credit card | `credit_card_details` | MATCHED | Drawn on the card page | IMPLEMENTED, NOT VISUALLY VERIFIED | `planning/PlanningScreen.kt:606` | Same functions, reactivating added |
| CNF-08 | Remove loan | `loan_details` | MATCHED | Drawn on the loan page | IMPLEMENTED, NOT VISUALLY VERIFIED | `planning/PlanningScreen.kt:621` | Same functions |
| CNF-09 | Delete goal | `goal_details` | MATCHED | Drawn on the goal page | IMPLEMENTED, NOT VISUALLY VERIFIED | `planning/PlanningScreen.kt:629` | Same functions |
| CNF-10 | Remove bill | None | MISSING | The Stitch bill page offers only pause | LEGACY UI | `planning/PlanningScreen.kt:637` | Same functions |
| CNF-11 | Remove account | `account_details` | MATCHED | Drawn on the account page | IMPLEMENTED, NOT VISUALLY VERIFIED | `accounts/AccountPages.kt:460` | Same functions |
| CNF-12 | Delete salary record | None | MISSING | Not drawn | IMPLEMENTED, NOT VISUALLY VERIFIED | `salary/SalaryScreen.kt:229` | Same functions |
| CNF-13 | Turn off screenshot protection | None | MISSING | sensitive_content_protection has the switch without a warning | IMPLEMENTED, NOT VISUALLY VERIFIED | `security/SecurityScreen.kt:94` | Same functions |
| CNF-14 | Disconnect an app | None | MISSING | Not drawn | LEGACY UI | `settings/ConnectedAppsSection.kt:178` | Same functions |

### Insights

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| INS-01 | Overview | `insights`, `cash_flow_overview`, `spending_overview` | PARTIAL | Cash flow and spending are drawn; the payment-method mix and the year in review are not | IMPLEMENTED AND VERIFIED | `insights/InsightsPages.kt:256` | Same functions, on several pages |
| INS-02 | Category breakdown | `category_breakdown`, `category_spending_details` | MATCHED | Shares, amounts and comparison are drawn | IMPLEMENTED AND VERIFIED | `insights/InsightsPages.kt:309` | Same functions |
| INS-03 | Net worth and investments | `net_worth_overview`, `asset_liability_breakdown`, `asset_liability_details` | PARTIAL | Net worth, trend and holdings are drawn. Interest estimates, maturity projection and the forecast are not | IMPLEMENTED AND VERIFIED | `insights/WealthPages.kt:63` | Same functions, forecast moved to Cash flow |
| INS-04 | Tax planner | None | MISSING | Nothing about income tax regimes in the archive | LEGACY UI | `insights/InsightsInvestmentsAndTax.kt:235` | Same functions |
| INS-05 | Career, CTC and EPFO | None | MISSING | salary_breakdown, salary_history and the epf screens touch single figures; no screen joins CTC, take-home ratio, projection and passbook | LEGACY UI | `insights/InsightsCareerTab.kt:92` | Same functions |
| INS-06 | Financial health | `financial_health_overview`, `financial_health_details` | MATCHED | Score, measures and limits of the data are drawn | IMPLEMENTED AND VERIFIED | `insights/WealthPages.kt:202` | Same functions |
| INS-07 | EPFO holding form | `add_edit_pf_information` | PARTIAL | The Stitch form has UAN digits, opening balance and establishment; not rate or monthly amounts | LEGACY UI | `insights/InsightsInvestmentsAndTax.kt:116` | Same functions |
| INS-08 | Savings interest rate | None | MISSING | Not drawn | IMPLEMENTED, NOT VISUALLY VERIFIED | `insights/InsightsInvestmentsAndTax.kt:81` | Same functions |
| INS-09 | Tax inputs | None | MISSING | Not drawn | LEGACY UI | `insights/InsightsInvestmentsAndTax.kt:490` | Same functions |
| INS-10 | Export menu | `export_options`, `reports_overview` | CONSOLIDATED | Combined into the export and report pages. Sharing a text summary is not drawn | IMPLEMENTED AND VERIFIED | `insights/WealthPages.kt:303` | Same functions |

### AI

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| AIC-01 | AI chat | None | MISSING | The archive has no AI screen at all | LEGACY UI | `insights/AiChatSheet.kt:137` | Same functions |
| AIC-02 | Chat history drawer | None | MISSING | Not drawn | LEGACY UI | `insights/AiChatSheet.kt:758` | Same functions |

### Planning

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| PLN-01 | Budgets | `budgets_overview`, `budget_details` | PARTIAL | Budgets and their states are drawn. Safe to spend, unassigned money and rollover are not | IMPLEMENTED AND VERIFIED | `planning/BudgetPages.kt:94` | Same functions |
| PLN-02 | Credit cards | `credit_cards_overview`, `credit_card_details`, `card_activity_payments` | PARTIAL | Cards, EMIs, payments and the empty state are drawn. Unbilled spending, "New bill not received yet" and the credit score entry are not | IMPLEMENTED AND VERIFIED | `planning/CardPages.kt:82` | Same functions |
| PLN-03 | Loans and EMIs | `loans_overview`, `loan_details` | PARTIAL | Loans are drawn. The EMI found in SMS that still needs details, and the verified or estimated mark, are not | IMPLEMENTED AND VERIFIED | `planning/LoanPages.kt:87` | Same functions |
| PLN-04 | Savings goals | `savings_goals`, `goal_details` | MATCHED | Goals, states and contributions are drawn | IMPLEMENTED AND VERIFIED | `planning/GoalPages.kt:60` | Same functions, withdrawal added |
| PLN-05 | Recurring bills | `recurring_payments` | PARTIAL | Bills and paused bills are drawn. Detected subscriptions (Track or Ignore) and price-rise notices are not | IMPLEMENTED AND VERIFIED | `planning/BillPages.kt:69` | Same functions |
| PLN-06 | Calendar | `financial_calendar` | PARTIAL | The month and event list are drawn. Spending heat and the day details are not | IMPLEMENTED AND VERIFIED | `planning/CalendarPage.kt:88` | Same functions |
| PLN-07 | Budget form | `create_edit_budget` | PARTIAL | Rollover, "All expenses" and four alert levels are missing from the design | IMPLEMENTED AND VERIFIED | `planning/PlanningForms.kt:94` | Same functions, editing added |
| PLN-08 | Credit card form | `add_edit_card` | PARTIAL | Only the optional statement balance is missing | IMPLEMENTED AND VERIFIED | `planning/PlanningForms.kt:186` | Same functions, editing added |
| PLN-09 | Pay a card bill | None | MISSING | Stitch has only a "Record bill payment" button and states that the app never starts payments. The handoff to a UPI app is not drawn | PARTIALLY IMPLEMENTED | `planning/PlanningSmartSheets.kt:65` | Same functions |
| PLN-10 | Loan form | `add_edit_loan` | PARTIAL | Drawn with principal, name, lender, rate, EMI, tenure and start date. Loan type, EMIs already paid, due day, verified balance, linked account and "leave the rate blank" are missing | IMPLEMENTED AND VERIFIED | `planning/PlanningForms.kt:344` | Same functions |
| PLN-11 | Schedule and prepayment simulator | `repayment_schedule` | PARTIAL | The schedule is drawn, the simulator is not | IMPLEMENTED, NOT VISUALLY VERIFIED | `planning/PlanningForms.kt:561` | Same functions |
| PLN-12 | Salary record form | `salary_configuration` | PARTIAL | The Stitch form lists components. Starting from CTC, fixed share and variable pay are not drawn | IMPLEMENTED AND VERIFIED | `salary/SalaryForms.kt:207` | Same functions, components added |
| PLN-13 | Goal form | `create_edit_goal` | MATCHED | Drawn | IMPLEMENTED AND VERIFIED | `planning/PlanningForms.kt:406` | Same functions |
| PLN-14 | Goal contribution | `add_contribution` | MATCHED | Drawn, with the note that no money moves | IMPLEMENTED AND VERIFIED | `planning/PlanningForms.kt:441` | Same functions |
| PLN-15 | Goal simulator | None | MISSING | Not drawn | LEGACY UI | `planning/PlanningP1Sheets.kt:45` | Same functions |
| PLN-16 | Recurring bill form | `add_edit_recurring_payment` | MATCHED | Drawn | IMPLEMENTED AND VERIFIED | `planning/PlanningForms.kt:523` | Same functions |
| PLN-17 | Which payment was this? | None | MISSING | salary_credit_matching shows the idea for salary only | LEGACY UI | `planning/PlanningDialogs.kt:82` | Same functions |
| PLN-18 | Loan payment history | `repayment_schedule`, `emi_details` | PARTIAL | Paid and coming EMIs are drawn. Missing matches, how the loan started and unlinking are not | PARTIALLY IMPLEMENTED | `planning/PlanningDialogs.kt:277` | Same functions |
| PLN-19 | Bill history | `recurring_payment_details` | PARTIAL | History and pause are drawn; skipping one cycle is not | IMPLEMENTED AND VERIFIED | `planning/BillPages.kt:297` | Same functions |
| PLN-20 | Credit score | None | MISSING | The only mention in the archive is a note that the health score is not a credit score | PARTIALLY IMPLEMENTED | `planning/CreditScoreSheet.kt:71` | Same functions |
| PLN-21 | Log a credit score | None | MISSING | Not drawn | LEGACY UI | `planning/CreditScoreSheet.kt:247` | Same functions |
| PLN-22 | Set credit limit | `add_edit_card` | CONSOLIDATED | A field of the card form | IMPLEMENTED AND VERIFIED | `planning/PlanningForms.kt:186` | Same functions |
| PLN-23 | Rename a card EMI | None | MISSING | Not drawn | LEGACY UI | `planning/PlanningScreen.kt:537` | Same functions |

### Settings

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| SET-01 | Settings overview | `settings` | PARTIAL | Theme, security, backup, import and help are drawn. Google account, search and eight areas (salary, insurance, Gmail, AI, connected apps, reminders, automatic sync, about) are not | IMPLEMENTED AND VERIFIED | `settings/SettingsScreen.kt:718` | Same functions |
| SET-02 | Bank accounts | `accounts_overview`, `account_details` | PARTIAL | Accounts are drawn. Asking the bank for a balance, UPI app, *99# and the SMS scan are not | IMPLEMENTED AND VERIFIED | `accounts/AccountPages.kt:355` | Same functions, manual accounts added |
| SET-03 | Cards in Accounts & Cards | `credit_cards_overview`, `credit_card_details` | CONSOLIDATED | Same information as the Stitch card pages, which the app builds under Planning | LEGACY UI | `settings/SettingsScreen.kt:1825` | Same functions |
| SET-04 | Salary records and monthly pay | `salary_overview`, `monthly_salary_details`, `salary_reconciliation`, `payslip_discovery` | MATCHED | Records, matching, differences and Drive search are drawn | IMPLEMENTED AND VERIFIED | `salary/SalaryPages.kt:140` | Same functions |
| SET-05 | Provident fund | `epf_overview`, `epf_contribution_history` | PARTIAL | Balance and history are drawn. The missed call, EPFO SMS as a source and withdrawals are not | IMPLEMENTED AND VERIFIED | `salary/EpfPages.kt:230` | Same functions |
| SET-06 | Insurance vault | None | MISSING | No insurance design | LEGACY UI | `settings/InsuranceVaultSection.kt:78` | Same functions |
| SET-07 | Gmail statements | None | MISSING | payslip_discovery names Gmail for payslips only. Statement import by e-mail is not drawn | LEGACY UI | `settings/SettingsScreen.kt:1218` | Same functions. Known issue: disconnecting offline leaves Google's grant |
| SET-08 | Appearance and motion | `personal_preferences`, `settings` | PARTIAL | Only the theme choice is drawn. Wallpaper colours, palettes, haptics and font are not | LEGACY UI | `settings/SettingsScreen.kt:1307` | Same functions |
| SET-09 | AI assistant settings | None | MISSING | No AI design | LEGACY UI | `settings/SettingsScreen.kt:1398` | Same functions |
| SET-10 | Connected apps | None | MISSING | No Splitup or MCP design | LEGACY UI | `settings/ConnectedAppsSection.kt:87` | Same functions. Its text still says balances are added to "Lent out" on Home, which Home no longer shows |
| SET-11 | Local MCP server | None | MISSING | Not drawn | LEGACY UI | `settings/LocalMcpServerCard.kt:55` | Same functions |
| SET-12 | Import and export | `data_import_overview`, `data_export_overview`, `export_format_selection` | MATCHED | Drawn in more detail than the original | IMPLEMENTED AND VERIFIED | `data/ImportPages.kt:43` | Same functions, checks and undo added |
| SET-13 | Security and backups | `app_lock_preferences`, `sensitive_content_protection`, `backup_restore_overview`, `automatic_backup_settings` | PARTIAL | Lock, screenshots and offline backups are drawn. Google Drive backup and the decoy PIN are not | IMPLEMENTED AND VERIFIED | `security/SecurityScreen.kt:38` | Same functions |
| SET-14 | Reminders | None | MISSING | add_edit_reminder is a single custom reminder and backup_reminder_settings covers backups. No page lists the nine kinds | LEGACY UI | `settings/SettingsScreen.kt:1640` | Same functions |
| SET-15 | Automatic sync | None | MISSING | automatic_backup_settings covers backups only | LEGACY UI | `settings/AutomaticSyncSection.kt:56` | Same functions |
| SET-16 | Permissions | `permission_status`, `application_permissions_manager` | PARTIAL | The list style is drawn. SMS, payment-app notifications, Gmail and WhatsApp are not | LEGACY UI | `settings/SettingsScreen.kt:1518` | Same functions, SMS explanation added |
| SET-17 | About and version history | None | MISSING | Stitch shows one version line in Settings | LEGACY UI | `settings/SettingsScreen.kt:1588` | Same functions; on Google Play updates point to the store |
| SET-18 | AI keys and sharing | None | MISSING | Not drawn | LEGACY UI | `settings/SettingsDialogs.kt:96` | Same functions |
| SET-19 | Card statement | `card_statements_billing` | PARTIAL | Figures are drawn; the EMI plans in the statement are not | LEGACY UI | `settings/CardStatementsSheets.kt:67` | Same functions |
| SET-20 | Card statement history | `card_statements_billing` | PARTIAL | The list and empty state are drawn; average, highest and the chart are not | LEGACY UI | `settings/CardStatementsSheets.kt:179` | Same functions |
| SET-21 | Payslip viewer | `payslip_document_preview` | MATCHED | Drawn | IMPLEMENTED AND VERIFIED | `salary/PayslipPages.kt:188` | Same functions |
| SET-22 | Backup passphrase | `backup_encryption_setup`, `backup_password_confirmation` | CONSOLIDATED | Drawn as full pages | PARTIALLY IMPLEMENTED | `settings/SettingsDialogs.kt:347` | Same functions. Offline backups use the new pages; Google Drive still opens the old dialog |
| SET-23 | Set app PIN | `create_app_pin`, `confirm_app_pin` | MATCHED | Drawn | IMPLEMENTED AND VERIFIED | `security/SecurityPages.kt:97` | Same functions |
| SET-24 | Set decoy PIN | None | MISSING | No decoy design | IMPLEMENTED, NOT VISUALLY VERIFIED | `security/SecurityPages.kt:164` | Same functions |
| SET-25 | Statement unlock details | None | MISSING | Not drawn | LEGACY UI | `settings/SettingsScreen.kt:537` | Same functions |
| SET-26 | Date of birth | None | MISSING | Not drawn for this use; a Material date picker | LEGACY UI | `settings/SettingsScreen.kt:565` | Same functions |
| SET-27 | Statement password recipe | None | MISSING | Not drawn | LEGACY UI | `settings/SettingsScreen.kt:628` | Same functions |
| SET-28 | Check balance with the bank | None | MISSING | Not drawn | LEGACY UI | `accounts/BalanceCheck.kt:54` | Same functions |
| SET-29 | Balance check limit reached | None | MISSING | Not drawn | LEGACY UI | `accounts/BalanceCheck.kt:46` | Same functions |
| SET-30 | Low-balance limit | None | MISSING | Not drawn | LEGACY UI | `settings/SettingsScreen.kt:1697` | Same functions |
| SET-31 | Daily run time | None | MISSING | Not drawn | LEGACY UI | `settings/AutomaticSyncSection.kt:173` | Same functions |
| SET-32 | Add an MCP app | None | MISSING | Not drawn | LEGACY UI | `settings/ConnectedAppsSection.kt:253` | Same functions |
| SET-33 | MCP item result | None | MISSING | Not drawn | LEGACY UI | `settings/ConnectedAppsSection.kt:240` | Same functions |
| SET-34 | Insurance policy form | None | MISSING | Not drawn | LEGACY UI | `settings/InsuranceVaultSection.kt:298` | Same functions |

### System

| ID | Original screen | Stitch design | Design status | What is covered or missing | App status | Current source | Functions today |
|---|---|---|---|---|---|---|---|
| SYS-01 | File picker and save dialog | `select_import_file` | NATIVE | Android draws it. Stitch has a list of its own, which would need access to all files | NOT APPLICABLE | `insights/InsightsScreen.kt:85` | Same functions |
| SYS-02 | Photo picker and camera | None | NATIVE | Android draws it | NOT APPLICABLE | `insights/AiChatSheet.kt:208` | Same functions |
| SYS-03 | Google sign-in and consent | None | NATIVE | Google draws it | NOT APPLICABLE | `settings/SettingsScreen.kt:274` | Same functions |
| SYS-04 | Android permission prompts | None | NATIVE | Android draws it. Stitch has pages explaining them beforehand | NOT APPLICABLE | `settings/SettingsScreen.kt:1452` | Same functions |
| SYS-05 | Fingerprint prompt | None | NATIVE | Android draws it | NOT APPLICABLE | `MainActivity.kt:246` | Same functions |
| SYS-06 | App chooser, share sheet and UPI apps | None | NATIVE | Android draws it | NOT APPLICABLE | `planning/PlanningSmartSheets.kt:178` | Same functions |
| SYS-07 | Dialler and WhatsApp | None | NATIVE | Other apps | NOT APPLICABLE | `accounts/BalanceCheck.kt:143` | Same functions |
| SYS-08 | Android settings and installer | None | NATIVE | Android draws it | NOT APPLICABLE | `settings/SettingsScreen.kt:1464` | Same functions |
| SYS-09 | Reminder notifications | `notification_privacy_settings` | NATIVE | Android draws it; Stitch shows a lock-screen sample | NOT APPLICABLE | `platform/notifications/AlertNotificationHelper.kt:87` | Same functions |
