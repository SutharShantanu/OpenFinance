# OpenFinance — Stitch UI Implementation Audit: Complete 204-Screen Matrix

**Audit date:** 2026-12-30  
**App build inspected:** `com.aistudio.openfinance.k7m9xp` `1.0.53-rc` (versionCode 2053), release APK SHA-256 `271ff20b…ae1df3f`, Android emulator `sdk_gphone64_x86_64`  
**Stitch archive:** `stitch_openfinance_android_redesign.zip` — 204 screen directories (204 HTML, 203 PNGs; `backup_portability_states_openfinance` has no PNG)  
**Primary audit report:** [STITCH_UI_IMPLEMENTATION_AUDIT.md](STITCH_UI_IMPLEMENTATION_AUDIT.md)  

> **Update, Sprint 9 (2026-12-31):** 102 of 204 rows (Phase 1: five primary routes and dark Home; Phase 2: twelve Planning screens; Accounts & Transactions: thirteen screens; Salary, Income, Payslips and EPF: twenty-seven screens; Backup & Restore: twenty screens; Import: seven screens; Export and reports: seven screens; Storage and personal data: ten screens) now use the Stitch layout, checked against debug-build emulator screenshots in [sprint8_phase1](stitch_audit/sprint8_phase1/), [sprint8_phase2](stitch_audit/sprint8_phase2/), [sprint8_accounts](stitch_audit/sprint8_accounts/) [sprint8_salary](stitch_audit/sprint8_salary/) [sprint9_backup](stitch_audit/sprint9_backup/) [sprint9_import](stitch_audit/sprint9_import/) [sprint9_reports](stitch_audit/sprint9_reports/) and [sprint9_storage](stitch_audit/sprint9_storage/). "Layout ported" means same structure, type and colours with the differences listed in the row, not pixel parity. The other 102 rows are unchanged; the counts and text below describe the audit before Phase 1.
>
> **Audit result before Phase 1: 0 of 204 Stitch screens are implemented with visual parity.** Every reachable surface still uses the legacy Material 3 Expressive layout. This matrix records whether an equivalent *function* is reachable (Legacy UI), only partly represented (Partial), not represented (Missing), or not visually verifiable because Stitch supplied no PNG (Unverifiable).

## Verdict definitions

| Field | Values | Meaning |
|---|---|---|
| Stitch UI parity | `No`, `Unverified` | Whether the screen’s Stitch layout/flow was observed in the installed app. `No` applies to all 203 screens with a PNG; the HTML-only screen is `Unverified`. |
| Functional coverage | `Legacy UI` | Core capability is reachable in the current M3 Expressive app, but on a different/legacy layout. **Not a visual match.** |
| | `Partial` | A subset of the Stitch screen’s capability exists in a tab, dialog, sheet, or another screen; key screen-level elements or flows are absent. |
| | `Missing` | No corresponding UI/screen/flow was found in current code. |
| | `Unverifiable` | Stitch archive has no PNG reference for this screen; HTML only. |

## Summary counts

| Functional coverage | Count | Share |
|---|---:|---:|
| **Legacy UI** | 65 | 31.9% |
| **Partial** | 81 | 39.7% |
| **Missing** | 57 | 27.9% |
| **Unverifiable** | 1 | 0.5% |
| **Total** | **204** | **100.0%** |

| Stitch UI parity | Count |
|---|---:|
| No (visual parity not implemented) | 203 |
| Unverified (no PNG) | 1 |

## Domain summary

| Domain | Legacy UI | Partial | Missing | Unverifiable | Total |
|---|---:|---:|---:|---:|---:|
| Accounts | 1 | 3 | 1 | 0 | 5 |
| Activity | 1 | 0 | 0 | 0 | 1 |
| Annual Summary | 1 | 0 | 0 | 0 | 1 |
| Backup & Restore | 8 | 8 | 6 | 1 | 23 |
| Cards | 1 | 4 | 0 | 0 | 5 |
| Cards / Insights | 0 | 1 | 0 | 0 | 1 |
| EPF / EPS | 3 | 3 | 0 | 0 | 6 |
| Education | 0 | 1 | 7 | 0 | 8 |
| Home | 2 | 0 | 0 | 0 | 2 |
| Import / Export | 0 | 6 | 11 | 0 | 17 |
| Income | 2 | 1 | 0 | 0 | 3 |
| Insights | 1 | 0 | 1 | 0 | 2 |
| Insights / Cash Flow | 0 | 3 | 0 | 0 | 3 |
| Insights / Health | 1 | 1 | 0 | 0 | 2 |
| Insights / Net Worth | 3 | 1 | 0 | 0 | 4 |
| Insights / Savings | 0 | 2 | 0 | 0 | 2 |
| Insights / Spending | 1 | 4 | 0 | 0 | 5 |
| Insights / States | 0 | 0 | 1 | 0 | 1 |
| Loans | 3 | 4 | 0 | 0 | 7 |
| Onboarding | 0 | 6 | 19 | 0 | 25 |
| Onboarding / Permissions | 0 | 1 | 1 | 0 | 2 |
| Payslips | 4 | 2 | 1 | 0 | 7 |
| Permissions | 3 | 0 | 0 | 0 | 3 |
| Planning | 1 | 0 | 0 | 0 | 1 |
| Planning / Bills | 1 | 3 | 1 | 0 | 5 |
| Planning / Budgets | 1 | 4 | 0 | 0 | 5 |
| Planning / Calendar | 1 | 1 | 0 | 0 | 2 |
| Planning / Goals | 2 | 2 | 0 | 0 | 4 |
| Planning / IOUs | 3 | 1 | 0 | 0 | 4 |
| Privacy / Security | 1 | 5 | 0 | 0 | 6 |
| Reconciliation | 3 | 1 | 0 | 0 | 4 |
| Reports | 0 | 2 | 1 | 0 | 3 |
| Salary | 3 | 3 | 0 | 0 | 6 |
| Security | 1 | 0 | 0 | 0 | 1 |
| Security / App Lock | 5 | 2 | 0 | 0 | 7 |
| Settings | 1 | 3 | 0 | 0 | 4 |
| Settings / Data | 0 | 1 | 4 | 0 | 5 |
| Settings / Reset | 0 | 0 | 3 | 0 | 3 |
| Transactions | 6 | 1 | 0 | 0 | 7 |
| Transactions / Global | 1 | 0 | 0 | 0 | 1 |
| Transactions / SMS | 0 | 1 | 0 | 0 | 1 |

## Complete 204-screen matrix

| # | Stitch screen | Domain | Stitch UI parity | Functional coverage | Existing Kotlin source | Actual navigation path | Notes / evidence |
|---:|---|---|---|---|---|---|---|
| 1 | `account_balance_history_openfinance` | Accounts | **Layout ported** | **Stitch UI** | AccountPages.kt (AccountScreen, history) | Settings → Accounts & Cards → account (or Home → Bank cash) → History | Accounts & Transactions. Differences: Shows only months since the account was first used; balances are worked out from entries, not bank statements |
| 2 | `account_details_openfinance` | Accounts | **Layout ported** | **Stitch UI** | AccountPages.kt (AccountScreen) | Settings → Accounts & Cards → account (or Home → Bank cash) | Accounts & Transactions. Differences: Bank balance checks added; "Archive" replaces "Remove" once an account has entries; net worth inclusion follows archiving, there is no separate switch |
| 3 | `account_transactions_openfinance` | Accounts | **Layout ported** | **Stitch UI** | AccountPages.kt (AccountScreen, ledger) | Settings → Accounts & Cards → account (or Home → Bank cash) → All transactions | Accounts & Transactions. Differences: Running balance on each row, search and "+ Add" added; grouped by day |
| 4 | `accounts_overview_openfinance` | Accounts | **Layout ported** | **Stitch UI** | AccountPages.kt (accountsOverview) | Settings → Accounts & Cards, or Home → Bank cash | Accounts & Transactions. Differences: Shares its page with credit cards and SMS sync; archived accounts are listed too; balance source shown instead of "updated" time |
| 5 | `activity_openfinance` | Activity | **Layout ported** | **Stitch UI** | ActivityScreen.kt | Activity | Phase 1. Ledger layout follows Stitch. Differences: an extra tab row keeps Review/Categories/IOUs; Filters and Date chips kept; Paste SMS moved to the Sources page |
| 6 | `add_contribution_openfinance` | Planning / Goals | No | **Legacy UI** | PlanningScreen.kt › GoalsTab, GoalContributionSheet, CreateGoalSheet | Planning → Goals | GoalContributionSheet opened from Planning → Goals |
| 7 | `add_edit_account_openfinance` | Accounts | **Layout ported** | **Stitch UI** | AccountPages.kt (AccountFormSheet) | Accounts & Cards → Add bank account; account → Edit | Accounts & Transactions. Differences: No notes field (not in the data model); changing the balance adds a dated correction entry; close icon instead of back arrow |
| 8 | `add_edit_card_openfinance` | Cards | No | **Partial** | PlanningScreen.kt › CardsTab / CardStatementsSheets.kt | Planning → Cards | CreateCreditCardSheet + set limit/remove; no full edit-card form |
| 9 | `add_edit_income_source_openfinance` | Income | **Layout ported** | **Stitch UI** | SalaryForms.kt (IncomeSourceForm) | Income sources → Add, or source → Edit | Salary & EPF. Light: Yes. Dark: No. Screenshots: income_source_form.png. Differences: Nine income types and four frequencies in lists instead of tiles; there is no one-time frequency in the data model |
| 10 | `add_edit_loan_openfinance` | Loans | No | **Legacy UI** | PlanningScreen.kt › LoansTab, PlanningDialogs.kt | Planning → Loans | CreateLoanSheet supports create and edit |
| 11 | `add_edit_pf_information_openfinance` | EPF / EPS | **Layout ported** | **Stitch UI** | SalaryForms.kt (PfAccountForm) | Provident fund → Edit | Salary & EPF. Light: Yes. Dark: No. Screenshots: pf_form.png. Differences: Balance date added; saved digits are never shown again |
| 12 | `add_edit_recurring_payment_openfinance` | Planning / Bills | No | **Partial** | PlanningScreen.kt › BillsTab, CreateRecurringSheet | Planning → Bills | CreateRecurringSheet creates bills; no edit flow found |
| 13 | `add_edit_reminder_openfinance` | Planning / Bills | No | **Partial** | SettingsScreen.kt › Reminders | Settings → Reminders | Reminders section has global category toggles; no per-reminder editor |
| 14 | `add_your_first_account_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No first-account onboarding step; 4-step intro modal only |
| 15 | `additional_income_details_openfinance` | Income | **Layout ported** | **Stitch UI** | IncomePages.kt (IncomeSourcePage) | Income sources → source | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: source_light.png, source_dark.png. Differences: No TDS line: not stored, and tax is out of scope |
| 16 | `annual_financial_summary_openfinance` | Annual Summary | **Layout ported** | **Stitch UI** | IncomePages.kt (AnnualPage) | Salary → Annual summary | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: annual_light.png, annual_dark.png. Differences: Month list added; employee EPF, employer EPF and EPS listed separately |
| 17 | `annual_pf_summary_openfinance` | EPF / EPS | **Layout ported** | **Stitch UI** | EpfPages.kt (EpfAnnualPage) | Provident fund → Annual PF summary | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: epfannual_light.png, epfannual_dark.png. Differences: Withdrawals, missing months and EPS added; closing balance is on the overview |
| 18 | `app_lock_introduction_openfinance` | Onboarding | No | **Partial** | OnboardingIntroDialog.kt | First-run modal / Settings → About | 4-step OnboardingIntroDialog step 3 mentions App Lock; no intro flow |
| 19 | `app_lock_preferences_openfinance` | Security / App Lock | No | **Legacy UI** | AppLockOverlay.kt, MainActivity.kt, SettingsDialogs.kt | App Lock gate / Settings → Security & Backups | Settings→Security & Backups app-lock rows + SetPinDialog |
| 20 | `app_lock_screen_openfinance` | Security / App Lock | No | **Legacy UI** | AppLockOverlay.kt, MainActivity.kt, SettingsDialogs.kt | App Lock gate / Settings → Security & Backups | AppLockOverlay PIN gate with biometric/recovery |
| 21 | `application_permissions_manager_openfinance` | Permissions | No | **Legacy UI** | SettingsScreen.kt › Permissions, Sprint01Dialogs.kt SmsConsentDialog | Settings → Permissions | Settings→Permissions permission manager + SmsConsentDialog |
| 22 | `asset_liability_breakdown_openfinance` | Insights / Net Worth | No | **Legacy UI** | InsightsInvestmentsAndTax.kt › NetWorthAndInvestmentsTab | Insights → Net Worth | Net Worth tab shows assets/liabilities and asset breakdown |
| 23 | `asset_liability_details_openfinance` | Insights / Net Worth | No | **Partial** | InsightsInvestmentsAndTax.kt › NetWorthAndInvestmentsTab | Insights → Net Worth | Net Worth summary/breakdown; no asset/liability detail screen |
| 24 | `authentication_recovery_openfinance` | Security / App Lock | No | **Legacy UI** | AppLockOverlay.kt, MainActivity.kt, SettingsDialogs.kt | App Lock gate / Settings → Security & Backups | AppLockOverlay recovery dialog uses device credential |
| 25 | `automatic_backup_settings_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (SchedulePage) | Backup & data → Scheduled backups | Backup & data. Light: Yes. Dark: Yes. Screenshots: automatic_backup_settings_light.png, automatic_backup_settings_dark.png. Differences: No battery or Wi-Fi switches: the file is local and Android already defers the work |
| 26 | `automatic_lock_settings_openfinance` | Security / App Lock | No | **Partial** | AppLockOverlay.kt, MainActivity.kt, SettingsDialogs.kt | App Lock gate / Settings → Security & Backups | App lock applies on open; no auto-lock timeout options |
| 27 | `backup_data_selection_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (IncludePage) | Create backup → Included data | Backup & data. Light: Yes. Dark: No. Screenshots: backup_data_selection_light.png. Differences: Six groups instead of five: investments and IOUs are their own group |
| 28 | `backup_destination_selection_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (DestinationPage) | Create backup → Destination | Backup & data. Light: Yes. Dark: No. Screenshots: backup_destination_selection_light.png. Differences: "Save as one file" instead of a separate SD card row; the system picker covers SD cards |
| 29 | `backup_details_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (BackupDetailsPage) | Backup history → backup | Backup & data. Light: Yes. Dark: No. Screenshots: backup_details_light.png. Differences: Delete added |
| 30 | `backup_encryption_setup_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (PasswordPage) | Create backup → Continue | Backup & data. Light: Yes. Dark: Yes. Screenshots: backup_encryption_setup_light.png, backup_encryption_setup_dark.png. Differences: Show and remember switches; choice of the saved passphrase |
| 31 | `backup_history_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (HistoryPage) | Backup & data → Backup history | Backup & data. Light: Yes. Dark: No. Screenshots: backup_history_light.png. Differences: No resume: an interrupted backup is removed, not kept |
| 32 | `backup_password_confirmation_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | RestorePages.kt (UnlockPage) | Restore → choose a backup | Backup & data. Light: Yes. Dark: No. Screenshots: backup_password_confirmation_light.png. Differences: "Forgot passphrase" is a sentence, since nothing can recover it |
| 33 | `backup_portability_states_openfinance` | Backup & Restore | Unverified | **Unverifiable** | StateComponents.kt (unused) | No dedicated route | Stitch archive has HTML only (no PNG); StateComponents unused |
| 34 | `backup_preferences_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (BackupPreferencesPage) | Backup & data → Preferences | Backup & data. Light: Yes. Dark: No. Screenshots: backup_preferences_light.png. Differences: No reminder row: backup reminders are not built |
| 35 | `backup_progress_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (ProgressPage) | Start encrypted backup | Backup & data. Light: Yes. Dark: No. Screenshots: backup_progress_light.png. Differences: Four real stages, no invented percentage; cancel, no pause |
| 36 | `backup_reminder_settings_openfinance` | Planning / Bills | No | **Missing** | — | No dedicated route | No backup reminder settings found |
| 37 | `backup_restore_overview_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (BackupOverviewPage) | Settings → Backup & data | Backup & data. Light: Yes. Dark: Yes. Screenshots: backup_restore_overview_light.png, backup_restore_overview_dark.png. Differences: CSV, JSON and .pwbackup actions and the Drive link kept here; undo row after a restore; no "supporting states" list |
| 38 | `backup_security_settings_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (BackupSecurityPage) | Backup & data → Encryption | Backup & data. Light: Yes. Dark: No. Screenshots: backup_security_settings_light.png. Differences: Recovery and privacy notes shown in place instead of on more pages |
| 39 | `backup_storage_details_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (BackupStoragePage) | Backup & data → Backup storage | Backup & data. Light: Yes. Dark: No. Screenshots: backup_storage_details_light.png. Differences: Automatic files: newest five kept, not three |
| 40 | `backup_verification_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (ProgressPage) | After a backup | Backup & data. Light: Yes. Dark: No. Screenshots: backup_verification_light.png. Differences: Lists only checks that are really made |
| 41 | `biometric_setup_openfinance` | Security | No | **Legacy UI** | SettingsScreen.kt › Security & Backups, BiometricPrompt | Settings → Security & Backups | Settings fingerprint toggle + BiometricPrompt fallback |
| 42 | `budget_alerts_openfinance` | Planning / Budgets | No | **Partial** | SettingsScreen.kt › Reminders | Settings → Reminders | Reminders has Budget limits toggle; no budget alert configuration screen |
| 43 | `budget_details_openfinance` | Planning / Budgets | **Layout ported** | **Stitch UI** | BudgetPages.kt (BudgetDetailPage) | Planning → Budgets → budget | Phase 2. Differences: setup list and copy/delete added |
| 44 | `budget_history_openfinance` | Planning / Budgets | No | **Partial** | PlanningScreen.kt › BudgetsTab, CreateBudgetSheet | Planning → Budgets | Duplicate to next month only; no budget history view |
| 45 | `budgets_overview_openfinance` | Planning / Budgets | **Layout ported** | **Stitch UI** | BudgetPages.kt (BudgetsPage) | Planning → Budgets | Phase 2. Differences: month arrows; safe-to-spend and income plan added; no History or Alerts links |
| 46 | `card_activity_payments_openfinance` | Cards | No | **Partial** | PlanningScreen.kt › CardsTab / CardStatementsSheets.kt | Planning → Cards | Expanded card shows limits/EMIs and pay action; no activity screen |
| 47 | `card_statements_billing_openfinance` | Cards | No | **Partial** | PlanningScreen.kt › CardsTab / CardStatementsSheets.kt | Planning → Cards | Statement/min-due/unbilled shown inline; no billing screen |
| 48 | `cash_flow_details_openfinance` | Insights / Cash Flow | No | **Partial** | InsightsScreen.kt › OverviewTab | Insights → Overview | Overview shows cash-flow chart/totals; no cash-flow detail screen |
| 49 | `cash_flow_history_openfinance` | Insights / Cash Flow | No | **Partial** | InsightsScreen.kt › OverviewTab | Insights → Overview | Overview shows 6-month cash-flow trend; no history screen |
| 50 | `cash_flow_overview_openfinance` | Insights / Cash Flow | No | **Partial** | InsightsScreen.kt › OverviewTab | Insights → Overview | Overview includes cash-flow summary; no dedicated overview screen |
| 51 | `category_breakdown_openfinance` | Insights / Spending | No | **Legacy UI** | InsightsScreen.kt › CategoriesBreakdownTab / OverviewTab | Insights → Categories / Overview | Insights → Categories tab (donut/list) |
| 52 | `category_spending_details_openfinance` | Insights / Spending | No | **Partial** | InsightsScreen.kt › CategoriesBreakdownTab / OverviewTab | Insights → Categories / Overview | Category rows show share/amount; no spending-detail screen |
| 53 | `clear_application_cache_openfinance` | Settings / Data | **Layout ported** | **Stitch UI** | StoragePages.kt (ClearCachePage) | Personal data → Clear temporary files | Storage and personal data. Light: Yes. Dark: Yes. Screenshots: clear_application_cache_light.png, clear_application_cache_dark.png. Differences: none found |
| 54 | `confirm_app_pin_openfinance` | Security / App Lock | No | **Legacy UI** | AppLockOverlay.kt, MainActivity.kt, SettingsDialogs.kt | App Lock gate / Settings → Security & Backups | SetPinDialog confirms PIN entry |
| 55 | `create_app_pin_openfinance` | Security / App Lock | No | **Legacy UI** | AppLockOverlay.kt, MainActivity.kt, SettingsDialogs.kt | App Lock gate / Settings → Security & Backups | SetPinDialog creates/sets app PIN |
| 56 | `create_backup_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (CreateBackupPage) | Backup & data → Create backup now | Backup & data. Light: Yes. Dark: Yes. Screenshots: create_backup_light.png, create_backup_dark.png. Differences: Size is an estimate and says so |
| 57 | `create_edit_budget_openfinance` | Planning / Budgets | No | **Partial** | PlanningScreen.kt › BudgetsTab, CreateBudgetSheet | Planning → Budgets | CreateBudgetSheet creates budgets; no edit-budget action found |
| 58 | `create_edit_goal_openfinance` | Planning / Goals | No | **Partial** | PlanningScreen.kt › GoalsTab, GoalContributionSheet, CreateGoalSheet | Planning → Goals | CreateGoalSheet creates goals; no edit-goal action found |
| 59 | `credit_card_details_openfinance` | Cards | **Layout ported** | **Stitch UI** | CardPages.kt (CardDetailPage) | Planning → Cards → card | Phase 2. Statement facts, EMIs and recent activity sit on this page instead of separate screens |
| 60 | `credit_cards_overview_openfinance` | Cards | **Layout ported** | **Stitch UI** | CardPages.kt (CardsPage) | Planning → Cards | Phase 2. Differences: credit score and archived cards added |
| 61 | `credit_utilization_analysis_openfinance` | Cards / Insights | No | **Partial** | PlanningScreen.kt › CardsTab + InsightsScreen.kt | Planning → Cards / Insights | Utilization bar in Cards tab; no dedicated utilization analysis |
| 62 | `currency_locale_setup_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No currency/locale onboarding step |
| 63 | `data_collection_diagnostics_openfinance` | Settings / Data | **Layout ported** | **Stitch UI** | StoragePages.kt (DiagnosticsPage) | Personal data → Data & diagnostics | Storage and personal data. Light: Yes. Dark: Yes. Screenshots: data_collection_diagnostics_light.png, data_collection_diagnostics_dark.png. Differences: No diagnostic log switch: the app keeps no log. Database check, task results and a copyable summary instead |
| 64 | `data_deletion_complete_openfinance` | Settings / Reset | **Layout ported** | **Stitch UI** | StoragePages.kt (DeletedPage) | After a deletion | Storage and personal data. Light: Yes. Dark: No. Screenshots: data_deletion_complete_light.png. Differences: After a full reset Android closes the app, so there is no page then |
| 65 | `data_export_overview_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ReportPages.kt (ExportOverviewPage) | Backup & data → Data export | Export and reports. Light: Yes. Dark: Yes. Screenshots: data_export_overview_light.png, data_export_overview_dark.png. Differences: Links to reports and both backup formats added |
| 66 | `data_import_overview_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ImportPages.kt (ImportOverviewPage) | Backup & data → Data import | Data import. Light: Yes. Dark: Yes. Screenshots: data_import_overview_light.png, data_import_overview_dark.png. Differences: Backup files open Restore & recovery |
| 67 | `data_ownership_overview_openfinance` | Privacy / Security | No | **Partial** | SettingsScreen.kt › Security & Backups / About | Settings → Security & Backups / About | About explains on-device ownership; no data-ownership screen |
| 68 | `data_storage_explanation_openfinance` | Privacy / Security | No | **Partial** | SettingsScreen.kt › Security & Backups / About | Settings → Security & Backups / About | About rows explain data storage; no storage-explanation screen |
| 69 | `debt_commitments_openfinance` | Loans | No | **Partial** | PlanningScreen.kt › LoansTab, PlanningDialogs.kt | Planning → Loans | Loans tab shows EMI/outstanding; no debt-commitments breakdown |
| 70 | `delete_confirmation_openfinance` | Transactions / Global | **Layout ported** | **Stitch UI** | StoragePages.kt (TypedConfirmPage) | Delete → Continue | Storage and personal data. Light: Yes. Dark: No. Screenshots: delete_confirmation_light.png. Differences: Lists what goes; single items elsewhere keep their short dialog |
| 71 | `delete_financial_records_openfinance` | Settings / Reset | **Layout ported** | **Stitch UI** | StoragePages.kt (DeleteRecordsPage) | Personal data → Delete financial records | Storage and personal data. Light: Yes. Dark: Yes. Screenshots: delete_financial_records_light.png, delete_financial_records_dark.png. Differences: Six kinds instead of four |
| 72 | `document_import_history_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ImportPages.kt (ImportHistoryPage) | Data import → History | Data import. Light: Yes. Dark: No. Screenshots: document_import_history_light.png. Differences: Lists CSV imports. Payslip files are listed in the payslip library |
| 73 | `document_management_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | StoragePages.kt (DocumentsPage) | Personal data → Documents | Storage and personal data. Light: Yes. Dark: Yes. Screenshots: document_management_light.png, document_management_dark.png. Differences: Lists files here; no Form 16 or passbook files, since the app does not store them |
| 74 | `duplicate_records_review_openfinance` | Transactions / SMS | **Layout ported** | **Stitch UI** | ActivityPages.kt (DuplicateReviewPage) | Activity → Review → possible duplicates | Accounts & Transactions. Differences: Covers alerts and imported rows waiting for review; not yet a step inside an import flow |
| 75 | `edit_transaction_openfinance` | Transactions | **Layout ported** | **Stitch UI** | TransactionEditorDialog.kt | Transaction detail → Edit | Accounts & Transactions. Differences: Refund type added; same extras as the record form; split rows keep the older outlined fields |
| 76 | `emi_details_openfinance` | Loans | No | **Partial** | PlanningScreen.kt › LoansTab, PlanningDialogs.kt | Planning → Loans | Loan cards show EMI/due and schedule; no standalone EMI detail screen |
| 77 | `epf_account_details_openfinance` | EPF / EPS | **Layout ported** | **Stitch UI** | EpfPages.kt (EpfAccountPage) | Provident fund → EPF account details | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: epfaccount_light.png, epfaccount_dark.png. Differences: No member ID; EPFO SMS balance, missed call and withdrawals kept here |
| 78 | `epf_contribution_details_openfinance` | EPF / EPS | **Layout ported** | **Stitch UI** | EpfPages.kt (EpfMonthPage) | Contribution history → month | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: epfmonth_light.png, epfmonth_dark.png. Differences: No total of all parts; edit, delete and note added; no document link |
| 79 | `epf_contribution_history_openfinance` | EPF / EPS | **Layout ported** | **Stitch UI** | EpfPages.kt (EpfHistoryPage) | Provident fund → Contribution history | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: epfhistory_light.png, epfhistory_dark.png. Differences: No combined monthly amount: the three parts are never added together |
| 80 | `epf_overview_openfinance` | EPF / EPS | **Layout ported** | **Stitch UI** | EpfPages.kt (EpfPage) | Salary → Provident fund | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: epf_light.png, epf_dark.png. Differences: EPS never added to the balance; missing months shown |
| 81 | `existing_data_import_choice_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No existing-data import choice in onboarding |
| 82 | `export_complete_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ReportPages.kt (ExportFilePage) | After saving | Export and reports. Light: Yes. Dark: Yes. Screenshots: export_complete_light.png, export_complete_dark.png. Differences: The place is chosen in the system picker, so no path is shown |
| 83 | `export_configuration_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ReportPages.kt (ExportScopePage) | Export format → Continue | Export and reports. Light: Yes. Dark: Yes. Screenshots: export_configuration_light.png, export_configuration_dark.png. Differences: Period and "leave out transfers" added; documents and preferences only go into an encrypted backup |
| 84 | `export_format_selection_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ReportPages.kt (ExportFormatPage) | Data export → Records | Export and reports. Light: Yes. Dark: Yes. Screenshots: export_format_selection_light.png, export_format_selection_dark.png. Differences: Encrypted archive is on the page before |
| 85 | `export_options_openfinance` | Import / Export | No | **Partial** | ReportPages.kt | Backup & data → Data export or Financial reports | Format choices are on the export format page and the options on the export scope page; no page of its own |
| 86 | `export_preview_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ReportPages.kt (ExportFilePage) | Export scope → Preview | Export and reports. Light: Yes. Dark: Yes. Screenshots: export_preview_light.png, export_preview_dark.png. Differences: none found |
| 87 | `export_progress_openfinance` | Import / Export | No | **Stitch UI** | ReportPages.kt (ExportFilePage) | While saving | Built, not seen on the emulator. No percentage. Too quick to capture |
| 88 | `file_access_permission_explanation_openfinance` | Onboarding / Permissions | No | **Missing** | — | No dedicated route | Android SAF file picker only; no permission-explanation screen |
| 89 | `financial_calendar_openfinance` | Planning / Calendar | **Layout ported** | **Stitch UI** | CalendarPage.kt | Planning → Calendar | Phase 2. Differences: month grid with spending shades kept above the Stitch list; events open the card, loan or bill itself, so there is no separate event page; no custom reminders |
| 90 | `financial_event_details_openfinance` | Planning / Calendar | No | **Partial** | PlanningScreen.kt › CalendarTab day panel | Planning → Calendar | Calendar day selection shows inline list; no event detail sheet |
| 91 | `financial_health_details_openfinance` | Insights / Health | No | **Partial** | InsightsScreen.kt › HealthTab | Insights → Health | Health tab shows score/factors; no dedicated details screen |
| 92 | `financial_health_overview_openfinance` | Insights / Health | No | **Legacy UI** | InsightsScreen.kt › HealthTab | Insights → Health | Insights → Health tab |
| 93 | `financial_opportunities_openfinance` | Insights | No | **Missing** | — (no engine/UI found) | No dedicated route | No financial opportunities UI or engine found |
| 94 | `financial_overview_introduction_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No financial overview introduction in onboarding |
| 95 | `financial_preferences_openfinance` | Settings | No | **Partial** | SettingsScreen.kt | Settings | Settings has scattered preferences; no financial-preferences screen |
| 96 | `financial_terminology_guide_openfinance` | Education | No | **Missing** | — | No dedicated route | No terminology guide UI |
| 97 | `first_account_setup_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No first-account setup wizard |
| 98 | `first_budget_setup_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No first-budget setup wizard |
| 99 | `first_run_home_dashboard_openfinance` | Onboarding | No | **Partial** | HomeScreen.kt | Home (empty state) | Home has empty-state dashboard; no first-run guided dashboard |
| 100 | `first_savings_goal_setup_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No first-savings-goal setup wizard |
| 101 | `getting_started_checklist_openfinance` | Education | No | **Missing** | — | No dedicated route | No getting-started checklist UI |
| 102 | `goal_details_openfinance` | Planning / Goals | **Layout ported** | **Stitch UI** | GoalPages.kt (GoalDetailPage) | Planning → Goals → goal | Phase 2. Differences: monthly amount needed, simulator and withdraw added; delete instead of archive; goals have no linked account |
| 103 | `help_getting_started_openfinance` | Education | No | **Partial** | OnboardingIntroDialog.kt (via About button) | Settings → About → Getting started guide | About button opens 4-step OnboardingIntroDialog; no help center |
| 104 | `home_dark_openfinance` | Home | **Layout ported** | **Stitch UI** | HomeScreen.kt | Home | Phase 1. Captured in dark theme |
| 105 | `home_openfinance` | Home | **Layout ported** | **Stitch UI** | HomeScreen.kt | Home | Phase 1. Layout follows Stitch. Differences: month arrows, alerts and AI buttons added; amounts under net worth are compact |
| 106 | `import_complete_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ImportPages.kt (ImportDonePage) | After an import | Data import. Light: Yes. Dark: No. Screenshots: import_complete_light.png. Differences: Balance before and after, and undo added |
| 107 | `import_confirmation_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ImportPages.kt (ImportConfirmPage) | Validation → Continue | Data import. Light: Yes. Dark: Yes. Screenshots: import_confirmation_light.png, import_confirmation_dark.png. Differences: Totals added |
| 108 | `import_data_mapping_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ImportPages.kt (ImportColumnsPage) | File analysis → Columns | Data import. Light: Yes. Dark: No. Screenshots: import_data_mapping_light.png. Differences: Eight fields, each with an example from the file |
| 109 | `import_file_analysis_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ImportPages.kt (ImportFilePage) | Data import → Choose a CSV file | Data import. Light: Yes. Dark: Yes. Screenshots: import_file_analysis_light.png, import_file_analysis_dark.png. Differences: Account is chosen here; currency is always INR and not shown |
| 110 | `import_payslip_openfinance` | Payslips | **Layout ported** | **Stitch UI** | SalaryForms.kt (PayslipForm) | Payslips → Import a PDF | Salary & EPF. Light: Yes. Dark: No. Screenshots: payslip_import_form.png. Differences: Opens after the system file picker; figures can be edited before saving; password step added |
| 111 | `import_progress_openfinance` | Import / Export | No | **Stitch UI** | ImportPages.kt (ImportDonePage) | During an import | Built, not seen on the emulator. No percentage: all rows are added in one step. Too quick to capture |
| 112 | `import_validation_openfinance` | Import / Export | **Layout ported** | **Stitch UI** | ImportPages.kt (ImportCheckPage) | File analysis → Check | Data import. Light: Yes. Dark: Yes. Screenshots: import_validation_light.png, import_validation_dark.png. Differences: Totals and first rows added |
| 113 | `income_analytics_openfinance` | Insights / Savings | **Layout ported** | **Stitch UI** | IncomePages.kt (IncomeAnalyticsPage) | Income sources → Income analytics | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: analytics_light.png, analytics_dark.png. Differences: Six-month list added; no Savings link |
| 114 | `income_sources_openfinance` | Income | **Layout ported** | **Stitch UI** | IncomePages.kt (IncomePage) | Salary → Income sources | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: income_light.png, income_dark.png. Differences: One list instead of recurring and other; expected, partial, overdue and received entries added |
| 115 | `initial_setup_overview_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No initial setup overview screen |
| 116 | `initial_setup_summary_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No initial setup summary screen |
| 117 | `insights_edge_empty_states_openfinance` | Insights / States | No | **Missing** | StateComponents.kt (unused), CommonComponents.kt EmptyStateCard | No dedicated route | StateComponents.kt added but unused; legacy empty cards only |
| 118 | `insights_openfinance` | Insights | **Layout ported** | **Stitch UI** | InsightsHub.kt | Insights | Phase 1. Layout follows Stitch. Differences: month arrows added; "Data & edge states" row omitted; tax row added |
| 119 | `loan_details_openfinance` | Loans | **Layout ported** | **Stitch UI** | LoanPages.kt (LoanDetailPage) | Planning → Loans → loan | Phase 2. Differences: payment history and prepayment simulator rows added |
| 120 | `loan_repayment_analysis_openfinance` | Loans | No | **Partial** | PlanningScreen.kt › LoansTab, PlanningDialogs.kt | Planning → Loans | Schedule & prepay simulator sheet; no dedicated repayment-analysis screen |
| 121 | `loans_overview_openfinance` | Loans | **Layout ported** | **Stitch UI** | LoanPages.kt (LoansPage) | Planning → Loans | Phase 2. Differences: EMIs found in SMS and closed loans added |
| 122 | `local_data_setup_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No local-data setup screen |
| 123 | `manage_backup_files_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | BackupPages.kt (ManageFilesPage) | Backup history → Delete old files | Backup & data. Light: Yes. Dark: No. Screenshots: manage_backup_files_light.png. Differences: The newest good backup can be deleted, after a warning |
| 124 | `merchant_analysis_openfinance` | Insights / Spending | No | **Partial** | InsightsScreen.kt › CategoriesBreakdownTab / OverviewTab | Insights → Categories / Overview | Merchant data in Year in Review/Intelligence; no merchant screen |
| 125 | `money_lent_borrowed_openfinance` | Planning / IOUs | No | **Legacy UI** | ActivityScreen.kt › IOUs tab, ActivityDebtsAndInspect.kt | Activity → IOUs | Activity → IOUs tab (PersonDebtsTab) |
| 126 | `monthly_financial_report_openfinance` | Reports | **Layout ported** | **Stitch UI** | ReportPages.kt (ReportPage) | Financial reports → Monthly financial report | Export and reports. Light: Yes. Dark: Yes. Screenshots: monthly_financial_report_light.png, monthly_financial_report_dark.png. Differences: Period, account and category filters added; net worth is its own statement |
| 127 | `monthly_salary_details_openfinance` | Salary | **Layout ported** | **Stitch UI** | SalaryPages.kt (SalaryMonthPage) | Salary → Monthly salary details | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: month_light.png, month_dark.png. Differences: Component lines come from the salary setup and say so; payslips do not store them |
| 128 | `net_worth_history_openfinance` | Insights / Net Worth | No | **Legacy UI** | InsightsInvestmentsAndTax.kt › NetWorthAndInvestmentsTab | Insights → Net Worth | Net Worth tab shows net-worth trajectory chart when data exists |
| 129 | `net_worth_overview_openfinance` | Insights / Net Worth | No | **Legacy UI** | InsightsInvestmentsAndTax.kt › NetWorthAndInvestmentsTab | Insights → Net Worth | Insights → Net Worth tab |
| 130 | `notification_permission_explanation_openfinance` | Onboarding / Permissions | No | **Partial** | SettingsScreen.kt › Permissions | Settings → Permissions | Permissions row explains notifications; no onboarding explanation screen |
| 131 | `notification_privacy_settings_openfinance` | Settings | No | **Partial** | SettingsScreen.kt | Settings | Reminders + screenshot block exist; no notification-privacy screen |
| 132 | `offline_mode_introduction_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No offline-mode introduction screen |
| 133 | `onboarding_completion_openfinance` | Onboarding | No | **Partial** | OnboardingIntroDialog.kt (last step) | First-run modal | 4-step modal ends with Open dashboard; no completion wizard |
| 134 | `onboarding_completion_summary_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No onboarding completion summary screen |
| 135 | `onboarding_introduction_openfinance` | Onboarding | No | **Partial** | OnboardingIntroDialog.kt | First-run modal / Settings → About | OnboardingIntroDialog: 4-step AlertDialog, not 24-screen wizard |
| 136 | `onboarding_privacy_states_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No onboarding privacy states screen |
| 137 | `optional_permissions_openfinance` | Onboarding | No | **Partial** | SettingsScreen.kt › Permissions | Settings → Permissions | Optional permissions live in Settings→Permissions; no onboarding step |
| 138 | `payslip_comparison_openfinance` | Payslips | **Layout ported** | **Stitch UI** | SalaryPages.kt (ComparePage, payslips only) | Payslips → Compare payslips | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: payslipcompare_light.png, payslipcompare_dark.png. Differences: Compares stored totals; no HRA or TDS lines |
| 139 | `payslip_details_openfinance` | Payslips | **Layout ported** | **Stitch UI** | PayslipPages.kt (PayslipPage) | Payslips → payslip | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: payslip_light.png, payslip_dark.png. Differences: Totals only: payslip earning lines, employee ID and PAN are not read or stored |
| 140 | `payslip_discovery_openfinance` | Payslips | **Layout ported** | **Stitch UI** | PayslipPages.kt (PayslipDiscoveryPage) | Payslips → Find in Google Drive | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: discover_light.png, discover_dark.png. Differences: No Gmail source: the app does not read payslips from Gmail |
| 141 | `payslip_document_preview_openfinance` | Payslips | **Layout ported** | **Stitch UI** | PayslipPages.kt (PayslipPreview) | Payslip → Open document | Salary & EPF. Light: Yes. Dark: No. Screenshots: payslip_preview.png. Differences: Shows the real PDF pages, not a redrawn payslip; password-protected PDFs open only outside the app |
| 142 | `payslip_library_openfinance` | Payslips | **Layout ported** | **Stitch UI** | PayslipPages.kt (PayslipLibraryPage) | Payslips → Full library | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: library_light.png, library_dark.png. Differences: No file size |
| 143 | `payslips_overview_openfinance` | Payslips | **Layout ported** | **Stitch UI** | PayslipPages.kt (PayslipsPage) | Salary → Payslips & documents | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: payslips_light.png, payslips_dark.png. Differences: Several missing months can show; manual entry added |
| 144 | `permission_status_openfinance` | Permissions | No | **Legacy UI** | SettingsScreen.kt › Permissions | Settings → Permissions | Permissions section shows per-permission status rows |
| 145 | `permissions_overview_openfinance` | Permissions | No | **Legacy UI** | SettingsScreen.kt › Permissions | Settings → Permissions | Settings → Permissions section |
| 146 | `person_details_openfinance` | Planning / IOUs | No | **Partial** | ActivityScreen.kt › IOUs tab, ActivityDebtsAndInspect.kt | Activity → IOUs | IOUs list shows person rows; no dedicated person detail screen |
| 147 | `personal_data_management_openfinance` | Settings / Data | **Layout ported** | **Stitch UI** | StoragePages.kt (PersonalDataPage) | Backup & data → Storage & personal data | Storage and personal data. Light: Yes. Dark: Yes. Screenshots: personal_data_management_light.png, personal_data_management_dark.png. Differences: Row to read older bank messages again after a deletion |
| 148 | `personal_preferences_openfinance` | Settings | No | **Partial** | SettingsScreen.kt | Settings | Appearance/Reminders/etc. exist; no personal-preferences screen |
| 149 | `planning_openfinance` | Planning | **Layout ported** | **Stitch UI** | PlanningHub.kt | Planning | Phase 1. Layout follows Stitch. Differences: month arrows and "Safe to spend" row added |
| 150 | `privacy_data_ownership_openfinance` | Privacy / Security | No | **Partial** | SettingsScreen.kt › Security & Backups / About | Settings | About/Security explain ownership; no dedicated ownership screen |
| 151 | `privacy_first_introduction_openfinance` | Onboarding | No | **Partial** | OnboardingIntroDialog.kt (step 1) | First-run modal | Onboarding modal step 1 mentions local-only privacy; no dedicated screen |
| 152 | `privacy_preferences_openfinance` | Privacy / Security | No | **Partial** | SettingsScreen.kt › Security & Backups; Home/Insights masking | Settings / Top bars | Screenshot blocking and balance masking exist; no privacy-preferences screen |
| 153 | `privacy_security_overview_openfinance` | Privacy / Security | No | **Partial** | SettingsScreen.kt › Security & Backups, Permissions | Settings | Security & Backups + Permissions; no privacy overview screen |
| 154 | `reconciliation_details_openfinance` | Reconciliation | **Layout ported** | **Stitch UI** | ReconciliationPages.kt (MatchPage) | Reconciliation → month | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: match_light.png, match_dark.png. Differences: “Mark difference as checked” instead of confirm and reject; needs a saved payslip |
| 155 | `reconciliation_history_openfinance` | Reconciliation | **Layout ported** | **Stitch UI** | ReconciliationPages.kt (ReconciliationLogPage) | Reconciliation → History | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: log_light.png, log_dark.png. Differences: Grouped by financial year; no date of matching, since it is not stored |
| 156 | `record_lending_or_borrowing_openfinance` | Planning / IOUs | No | **Legacy UI** | ActivityScreen.kt › IOUs tab, ActivityDebtsAndInspect.kt | Activity → IOUs | AddPersonDebtDialog for lending/borrowing |
| 157 | `record_repayment_openfinance` | Planning / IOUs | No | **Legacy UI** | ActivityScreen.kt › IOUs tab, ActivityDebtsAndInspect.kt | Activity → IOUs | SettlePersonDebtDialog for repayments |
| 158 | `record_transaction_openfinance` | Transactions | **Layout ported** | **Stitch UI** | TransactionEditorDialog.kt | Activity or account ledger → + | Accounts & Transactions. Differences: Transfers have From and To; splits, tags, receipt and pending added; dates after today are not allowed; close icon instead of back arrow |
| 159 | `record_your_first_transaction_openfinance` | Onboarding | No | **Missing** | — (editor exists in ActivityScreen.kt) | No dedicated route | No record-first-transaction onboarding step (editor exists elsewhere) |
| 160 | `recovery_information_openfinance` | Security / App Lock | No | **Partial** | AppLockOverlay.kt recovery dialog | App Lock gate | Recovery dialog text/action exists; no recovery-info screen |
| 161 | `recurring_payment_details_openfinance` | Planning / Bills | **Layout ported** | **Stitch UI** | BillPages.kt (BillDetailPage) | Planning → Bills → bill | Phase 2. Differences: link, record, skip and remove actions added |
| 162 | `recurring_payments_openfinance` | Planning / Bills | **Layout ported** | **Stitch UI** | BillPages.kt (BillsPage) | Planning → Bills | Phase 2. Differences: grouped by month and includes card bills and EMIs; headline is what is left to pay this month |
| 163 | `repayment_schedule_openfinance` | Loans | **Layout ported** | **Stitch UI** | LoanPages.kt (LoanSchedulePage) | Planning → Loans → loan → schedule | Phase 2. Differences: principal and interest shown instead of paying account |
| 164 | `report_preview_openfinance` | Reports | No | **Partial** | ReportPages.kt | Backup & data → Data export or Financial reports | The report page shows the statement exactly as exported; no paper-style preview |
| 165 | `reports_overview_openfinance` | Reports | **Layout ported** | **Stitch UI** | ReportPages.kt (ReportsOverviewPage) | Backup & data → Financial reports, or Insights → Reports → All reports | Export and reports. Light: Yes. Dark: Yes. Screenshots: reports_overview_light.png, reports_overview_dark.png. Differences: none found |
| 166 | `reset_application_openfinance` | Settings / Reset | **Layout ported** | **Stitch UI** | StoragePages.kt (ResetPage) | Personal data → Reset OpenFinance | Storage and personal data. Light: Yes. Dark: Yes. Screenshots: reset_application_light.png, reset_application_dark.png. Differences: Says when backups in app storage go too |
| 167 | `restore_complete_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | RestorePages.kt (RestoringPage) | After a restore | Backup & data. Light: Yes. Dark: No. Screenshots: restore_complete_light.png. Differences: Goes back to Backup & data instead of Home |
| 168 | `restore_confirmation_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | RestorePages.kt (ConfirmRestorePage) | Preview → Continue | Backup & data. Light: Yes. Dark: Yes. Screenshots: restore_confirmation_light.png, restore_confirmation_dark.png. Differences: Lists what is removed; red button for Replace |
| 169 | `restore_conflict_resolution_openfinance` | Backup & Restore | No | **Stitch UI** | RestorePages.kt (ConflictsPage) | Preview → Review changes | Built, not seen on the emulator. Newer version preselected instead of always "keep current". Covered by a UI test, not seen on the emulator |
| 170 | `restore_overview_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | RestorePages.kt (RestoreOverviewPage) | Backup & data → Restore & recovery | Backup & data. Light: Yes. Dark: No. Screenshots: restore_overview_light.png. Differences: none found |
| 171 | `restore_preview_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | RestorePages.kt (RestorePreviewPage) | Restore → unlock | Backup & data. Light: Yes. Dark: Yes. Screenshots: restore_preview_light.png, restore_preview_dark.png. Differences: Merge or Replace is chosen here; counts per record type added |
| 172 | `restore_progress_openfinance` | Backup & Restore | No | **Stitch UI** | RestorePages.kt (RestoringPage) | During a restore | Built, not seen on the emulator. No percentage. Too quick to capture with the sample data |
| 173 | `resume_setup_reminder_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No resume-setup reminder screen |
| 174 | `review_stored_information_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No review-stored-information onboarding screen |
| 175 | `salary_breakdown_openfinance` | Salary | **Layout ported** | **Stitch UI** | SalaryPages.kt (SalaryStructurePage) | Salary → Salary structure & CTC | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: structure_light.png, structure_dark.png. Differences: EPS shown apart from employer EPF; one-time pay and a growth estimate added; archive and delete added |
| 176 | `salary_comparison_openfinance` | Salary | **Layout ported** | **Stitch UI** | SalaryPages.kt (ComparePage) | Salary → Compare months | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: compare_light.png, compare_dark.png. Differences: Months are chosen from lists; EPF and EPS compared separately |
| 177 | `salary_configuration_openfinance` | Salary | **Layout ported** | **Stitch UI** | SalaryForms.kt (SalaryFormSheet) | Salary → Configure | Salary & EPF. Light: Yes. Dark: No. Screenshots: salary_form_components.png. Differences: Free list of components instead of six fixed boxes; monthly and yearly CTC entry kept. No salary account field: the data model has none |
| 178 | `salary_credit_matching_openfinance` | Reconciliation | No | **Built, not seen** | ReconciliationPages.kt (MatchPage, suggestions) | Reconciliation → month → Could one of these be it? | Salary & EPF. Light: No. Dark: No. Screenshots: none. Differences: Section of the match page; no match percentage, the reason is written out. Not seen on the emulator: the sample data has no such credit. Covered by a unit test |
| 179 | `salary_history_openfinance` | Salary | **Layout ported** | **Stitch UI** | SalaryPages.kt (SalaryHistoryPage) | Salary → Salary history | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: history_light.png, history_dark.png. Differences: Year tabs appear only for years with records |
| 180 | `salary_overview_openfinance` | Salary | **Layout ported** | **Stitch UI** | SalaryPages.kt (SalaryOverviewPage) | Settings → Salary & Income | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: overview_light.png, overview_dark.png. Differences: Extra rows for structure, revisions and annual summary; status names come from the reconciliation engine |
| 181 | `salary_reconciliation_openfinance` | Reconciliation | **Layout ported** | **Stitch UI** | ReconciliationPages.kt (ReconciliationPage) | Salary → Salary reconciliation | Salary & EPF. Light: Yes. Dark: Yes. Screenshots: reconcile_light.png, reconcile_dark.png. Differences: none found |
| 182 | `savings_analytics_openfinance` | Insights / Savings | No | **Partial** | InsightsScreen.kt › OverviewTab | Insights → Overview | Overview/Annual surfaces show savings; no dedicated savings analytics |
| 183 | `savings_goals_openfinance` | Planning / Goals | **Layout ported** | **Stitch UI** | GoalPages.kt (GoalsPage) | Planning → Goals | Phase 2. Layout follows Stitch |
| 184 | `search_filters_openfinance` | Transactions | **Layout ported** | **Stitch UI** | ActivityPages.kt (SearchFiltersPage) | Activity → Filters | Accounts & Transactions. Differences: Source, amount range and tags added |
| 185 | `select_backup_to_restore_openfinance` | Backup & Restore | **Layout ported** | **Stitch UI** | RestorePages.kt (SelectBackupPage) | Restore → Choose a backup | Backup & data. Light: Yes. Dark: No. Screenshots: select_backup_to_restore_light.png. Differences: none found |
| 186 | `select_import_file_openfinance` | Import / Export | No | **Partial** | SAF system picker | System file picker | Android SAF picker opens CSV; no in-app file-selection screen |
| 187 | `sensitive_content_protection_openfinance` | Privacy / Security | No | **Legacy UI** | SettingsScreen.kt › Security & Backups / About | Settings → Security & Backups / About | Security & Backups has Block screenshots & recents switch |
| 188 | `settings_openfinance` | Settings | **Layout ported** | **Stitch UI** | SettingsScreen.kt (SettingsOverviewPane) | Settings | Phase 1. Row style and groups follow Stitch. Differences: search, Google account and extra app sections; no vault size or storage row |
| 189 | `setup_progress_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No setup progress screen |
| 190 | `spending_overview_openfinance` | Insights / Spending | No | **Partial** | InsightsScreen.kt › CategoriesBreakdownTab / OverviewTab | Insights → Categories / Overview | Overview/Categories cover spending; no dedicated spending overview |
| 191 | `storage_cleanup_confirmation_openfinance` | Settings / Data | **Layout ported** | **Stitch UI** | StoragePages.kt (CleanupPage) | Storage → Unused documents | Storage and personal data. Light: Yes. Dark: Yes. Screenshots: storage_cleanup_confirmation_light.png, storage_cleanup_confirmation_dark.png. Differences: Seen only when empty. Removes payslip and receipt files no record uses; backup files are managed on their own page |
| 192 | `storage_data_usage_openfinance` | Settings / Data | **Layout ported** | **Stitch UI** | StoragePages.kt (StorageUsagePage) | Personal data → Storage & data usage | Storage and personal data. Light: Yes. Dark: Yes. Screenshots: storage_data_usage_light.png, storage_data_usage_dark.png. Differences: Statement data added; files in the user's own folders are not counted |
| 193 | `top_unusual_spending_openfinance` | Insights / Spending | No | **Partial** | InsightsScreen.kt › CategoriesBreakdownTab / OverviewTab | Insights → Categories / Overview | Unusual-spending alerts inline in Financial Intelligence card |
| 194 | `transaction_categories_openfinance` | Transactions | **Layout ported** | **Stitch UI** | CategoryPicker.kt, ActivityScreen.kt (Categories) | Category row in the form, detail and filters; Activity → Categories | Accounts & Transactions. Differences: A new category is added from the search text |
| 195 | `transaction_detail_openfinance` | Transactions | **Layout ported** | **Stitch UI** | TransactionDetail.kt | Activity or account ledger → transaction | Accounts & Transactions. Differences: Full page instead of a sheet; Duplicate and Track IOU added; no location or separate UPI reference, since neither is stored |
| 196 | `transaction_history_openfinance` | Transactions | **Layout ported** | **Stitch UI** | ActivityScreen.kt (TransactionsLedgerTab) | Activity → Transactions | Accounts & Transactions. Differences: Same screen as `activity`; day totals and Sources link added; the design's Empty and Loading tabs are demo states and are left out |
| 197 | `transaction_sources_openfinance` | Transactions | **Layout ported** | **Stitch UI** | ActivityPages.kt (TransactionSourcesPage) | Activity → Sources | Accounts & Transactions. Differences: Five real sources instead of four; no statement import result card, since import results are not stored yet |
| 198 | `understanding_budgets_openfinance` | Education | No | **Missing** | — | No dedicated route | No Understanding Budgets guide UI |
| 199 | `understanding_cash_flow_openfinance` | Education | No | **Missing** | — | No dedicated route | No Understanding Cash Flow guide UI |
| 200 | `understanding_credit_utilization_openfinance` | Education | No | **Missing** | — | No dedicated route | No Understanding Credit Utilization guide UI |
| 201 | `understanding_financial_insights_openfinance` | Education | No | **Missing** | — | No dedicated route | No Understanding Financial Insights guide UI |
| 202 | `understanding_net_worth_openfinance` | Education | No | **Missing** | — | No dedicated route | No Understanding Net Worth guide UI |
| 203 | `welcome_to_openfinance_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No welcome screen; app opens to Home/App Lock |
| 204 | `welcome_to_your_dashboard_openfinance` | Onboarding | No | **Missing** | — | No dedicated route | No dashboard welcome screen |
