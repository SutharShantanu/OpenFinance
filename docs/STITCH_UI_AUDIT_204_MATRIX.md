# OpenFinance — Google Stitch vs Android UI Audit (Complete 204-Screen Matrix)

**Date:** 2026-12-30  
**Reference Archive:** `stitch_openfinance_android_redesign.zip` (`204` screen directories, `204` HTML files, `203` PNG screenshots, `1` `openfinance_design_system.md`)  
**Audited Codebase:** Branch `stitch_revamp` (Sprint 0–5, Room v9, `225/225` unit tests passing, Nothing A009P Android 17.0)  

## Summary Counts (All 204 Stitch Screens Accounted For)

| Status | Count |
|---|---:|
| Partial | 91 |
| Missing | 32 |
| Core Match (Code) | 26 |
| Core Match (Expressive) | 20 |
| Core Match | 7 |
| Core Match (Live Export) | 6 |
| Missing (Standalone) | 5 |
| Core Match (Polish Fixed) | 4 |
| Core Match (Live SMS) | 3 |
| Core Match (Unverified PDF) | 3 |
| Core Match (Unverified Dialog) | 2 |
| Unverified (No PNG) | 1 |
| Core Match (Polish) | 1 |
| Missing (Dedicated) | 1 |
| Partial (Unverified Dark) | 1 |
| Partial (Token Default) | 1 |
| **Total** | **204** |

## Complete 204-Screen Matrix

| # | Stitch Screen | Assets | Domain | Android Target | Status | Notes |
|---:|---|---|---|---|---|---|
| 1 | `account_balance_history_openfinance` | PNG+HTML | Accounts | SettingsScreen.kt -> Accounts & Cards / AccountEngine.kt | **Partial** | Engine & CRUD live; balance history chart not standalone screen |
| 2 | `account_details_openfinance` | PNG+HTML | Accounts | SettingsScreen.kt -> Accounts & Cards / AccountEngine.kt | **Partial** | Engine & CRUD live; balance history chart not standalone screen |
| 3 | `account_transactions_openfinance` | PNG+HTML | Accounts | SettingsScreen.kt -> Accounts & Cards / AccountEngine.kt | **Partial** | Engine & CRUD live; balance history chart not standalone screen |
| 4 | `accounts_overview_openfinance` | PNG+HTML | Accounts | SettingsScreen.kt -> Accounts & Cards / AccountEngine.kt | **Partial** | Engine & CRUD live; balance history chart not standalone screen |
| 5 | `activity_openfinance` | PNG+HTML | Activity | ActivityScreen.kt (OpenFinanceRoute.Activity) | **Core Match (Expressive)** | Live-verified on A009P; Transactions/Review/Categories/IOUs tabs + Source filter |
| 6 | `add_contribution_openfinance` | PNG+HTML | Planning / Goals | PlanningDialogs.kt / SavingsGoalsEngine.kt | **Partial** | Contribute live; withdrawGoalContribution API not yet button-wired |
| 7 | `add_edit_account_openfinance` | PNG+HTML | Accounts | SettingsScreen.kt -> Accounts & Cards / AccountEngine.kt | **Partial** | Engine & CRUD live; balance history chart not standalone screen |
| 8 | `add_edit_card_openfinance` | PNG+HTML | Cards | PlanningScreen.kt / CardStatementsSheets.kt / CreditCardEngine.kt | **Partial** | Dialogs/sheets integrated inside Planning & Settings |
| 9 | `add_edit_income_source_openfinance` | PNG+HTML | Income | SalaryIncomeSprint4Section.kt -> Income tab | **Core Match (Expressive)** | Live-verified tab on A009P; Add/Edit/Archive/Schedule/Receipt dialogs |
| 10 | `add_edit_loan_openfinance` | PNG+HTML | Loans | PlanningScreen.kt / PlanningDialogs.kt / LoanEngine.kt | **Partial** | Combined in Loans tab & Schedule/Prepay simulator sheet |
| 11 | `add_edit_pf_information_openfinance` | PNG+HTML | EPF / EPS | SalaryIncomeSprint4Section.kt -> EPF/EPS tab / EpfoPassbookParser | **Core Match (Expressive)** | Live-verified 3 separate buckets; zero fabricated balances |
| 12 | `add_edit_recurring_payment_openfinance` | PNG+HTML | Planning / Bills | PlanningDialogs.kt / RecurringPaymentsEngine.kt | **Partial** | executeRecurringPayment API ready; UI button pending |
| 13 | `add_edit_reminder_openfinance` | PNG+HTML | Planning / Bills | PlanningDialogs.kt / RecurringPaymentsEngine.kt | **Partial** | executeRecurringPayment API ready; UI button pending |
| 14 | `add_your_first_account_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 15 | `additional_income_details_openfinance` | PNG+HTML | Income | SalaryIncomeSprint4Section.kt -> Income tab | **Core Match (Expressive)** | Live-verified tab on A009P; Add/Edit/Archive/Schedule/Receipt dialogs |
| 16 | `annual_financial_summary_openfinance` | PNG+HTML | Annual Summary | SalaryIncomeSprint4Section.kt -> Annual tab | **Core Match (Expressive)** | Live-verified on A009P (₹3,31,000 actual cash, honest no-YoY) |
| 17 | `annual_pf_summary_openfinance` | PNG+HTML | EPF / EPS | SalaryIncomeSprint4Section.kt -> EPF/EPS tab / EpfoPassbookParser | **Core Match (Expressive)** | Live-verified 3 separate buckets; zero fabricated balances |
| 18 | `app_lock_introduction_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 19 | `app_lock_preferences_openfinance` | PNG+HTML | Security / App Lock | AppLockOverlay.kt / MainActivity.kt / Settings | **Core Match (Code)** | 4-digit PIN, decoy PIN, lockout, 30s auto-lock, fail-closed recovery |
| 20 | `app_lock_screen_openfinance` | PNG+HTML | Security / App Lock | AppLockOverlay.kt / MainActivity.kt / Settings | **Core Match (Code)** | 4-digit PIN, decoy PIN, lockout, 30s auto-lock, fail-closed recovery |
| 21 | `application_permissions_manager_openfinance` | PNG+HTML | Permissions | SettingsScreen.kt -> Permissions / SmsConsentDialog | **Core Match (Live SMS)** | SMS consent dialog live-verified on A009P |
| 22 | `asset_liability_breakdown_openfinance` | PNG+HTML | Insights / Net Worth | InsightsInvestmentsAndTax.kt -> Net Worth tab | **Core Match (Code)** | Real breakdown + Sprint 5 honest history; dark pass unverified |
| 23 | `asset_liability_details_openfinance` | PNG+HTML | Insights / Net Worth | InsightsInvestmentsAndTax.kt -> Net Worth tab | **Core Match (Code)** | Real breakdown + Sprint 5 honest history; dark pass unverified |
| 24 | `authentication_recovery_openfinance` | PNG+HTML | Security / App Lock | AppLockOverlay.kt / MainActivity.kt / Settings | **Core Match (Code)** | 4-digit PIN, decoy PIN, lockout, 30s auto-lock, fail-closed recovery |
| 25 | `automatic_backup_settings_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 26 | `automatic_lock_settings_openfinance` | PNG+HTML | Security / App Lock | AppLockOverlay.kt / MainActivity.kt / Settings | **Core Match (Code)** | 4-digit PIN, decoy PIN, lockout, 30s auto-lock, fail-closed recovery |
| 27 | `backup_data_selection_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 28 | `backup_destination_selection_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 29 | `backup_details_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 30 | `backup_encryption_setup_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 31 | `backup_history_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 32 | `backup_password_confirmation_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt / Sprint01Dialogs.kt / OfbakArchiveManager | **Core Match (Live Export)** | .ofbak export dialog live-verified (min 8 chars); .pwbackup & Drive preserved |
| 33 | `backup_portability_states_openfinance` | HTML only | Backup & Restore | OfbakArchiveManager.kt / StateComponents.kt | **Unverified (No PNG)** | Stitch zip contains HTML only — no PNG reference screenshot |
| 34 | `backup_preferences_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 35 | `backup_progress_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 36 | `backup_reminder_settings_openfinance` | PNG+HTML | Planning / Bills | PlanningDialogs.kt / RecurringPaymentsEngine.kt | **Partial** | executeRecurringPayment API ready; UI button pending |
| 37 | `backup_restore_overview_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt / Sprint01Dialogs.kt / OfbakArchiveManager | **Core Match (Live Export)** | .ofbak export dialog live-verified (min 8 chars); .pwbackup & Drive preserved |
| 38 | `backup_security_settings_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 39 | `backup_storage_details_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 40 | `backup_verification_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt / Sprint01Dialogs.kt / OfbakArchiveManager | **Core Match (Live Export)** | .ofbak export dialog live-verified (min 8 chars); .pwbackup & Drive preserved |
| 41 | `biometric_setup_openfinance` | PNG+HTML | Security | MainActivity.kt / SettingsScreen.kt | **Core Match (Code)** | BiometricPrompt integration + onAuthenticationError handling |
| 42 | `budget_alerts_openfinance` | PNG+HTML | Planning / Budgets | PlanningDialogs.kt / BudgetEngine.kt | **Partial** | Create/Edit/Rollover live; duplicateBudget API not yet button-wired |
| 43 | `budget_details_openfinance` | PNG+HTML | Planning / Budgets | PlanningDialogs.kt / BudgetEngine.kt | **Partial** | Create/Edit/Rollover live; duplicateBudget API not yet button-wired |
| 44 | `budget_history_openfinance` | PNG+HTML | Planning / Budgets | PlanningDialogs.kt / BudgetEngine.kt | **Partial** | Create/Edit/Rollover live; duplicateBudget API not yet button-wired |
| 45 | `budgets_overview_openfinance` | PNG+HTML | Planning / Budgets | PlanningScreen.kt -> Budgets tab | **Core Match (Expressive)** | Live-verified on A009P (Safe to spend, rollover, wavy bars) |
| 46 | `card_activity_payments_openfinance` | PNG+HTML | Cards | PlanningScreen.kt / CardStatementsSheets.kt / CreditCardEngine.kt | **Partial** | Dialogs/sheets integrated inside Planning & Settings |
| 47 | `card_statements_billing_openfinance` | PNG+HTML | Cards | PlanningScreen.kt / CardStatementsSheets.kt / CreditCardEngine.kt | **Partial** | Dialogs/sheets integrated inside Planning & Settings |
| 48 | `cash_flow_details_openfinance` | PNG+HTML | Insights / Cash Flow | InsightsScreen.kt -> Overview tab | **Core Match (Code)** | 6-mo trend + 3-mo forecast; dark pass unverified |
| 49 | `cash_flow_history_openfinance` | PNG+HTML | Insights / Cash Flow | InsightsScreen.kt -> Overview tab | **Core Match (Code)** | 6-mo trend + 3-mo forecast; dark pass unverified |
| 50 | `cash_flow_overview_openfinance` | PNG+HTML | Insights / Cash Flow | InsightsScreen.kt -> Overview tab | **Core Match (Code)** | 6-mo trend + 3-mo forecast; dark pass unverified |
| 51 | `category_breakdown_openfinance` | PNG+HTML | Insights / Spending | InsightsScreen.kt -> Categories & Intelligence card | **Core Match (Code)** | Split/refund-aware + Sprint 5 spike alerts; dark pass unverified |
| 52 | `category_spending_details_openfinance` | PNG+HTML | Insights / Spending | InsightsScreen.kt -> Categories & Intelligence card | **Core Match (Code)** | Split/refund-aware + Sprint 5 spike alerts; dark pass unverified |
| 53 | `clear_application_cache_openfinance` | PNG+HTML | Settings / Data | SettingsScreen.kt (Demo reset / Wipe) | **Missing (Standalone)** | No dedicated cache/storage-usage analytics sub-screen |
| 54 | `confirm_app_pin_openfinance` | PNG+HTML | Security / App Lock | AppLockOverlay.kt / MainActivity.kt / Settings | **Core Match (Code)** | 4-digit PIN, decoy PIN, lockout, 30s auto-lock, fail-closed recovery |
| 55 | `create_app_pin_openfinance` | PNG+HTML | Security / App Lock | AppLockOverlay.kt / MainActivity.kt / Settings | **Core Match (Code)** | 4-digit PIN, decoy PIN, lockout, 30s auto-lock, fail-closed recovery |
| 56 | `create_backup_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt / Sprint01Dialogs.kt / OfbakArchiveManager | **Core Match (Live Export)** | .ofbak export dialog live-verified (min 8 chars); .pwbackup & Drive preserved |
| 57 | `create_edit_budget_openfinance` | PNG+HTML | Planning / Budgets | PlanningDialogs.kt / BudgetEngine.kt | **Partial** | Create/Edit/Rollover live; duplicateBudget API not yet button-wired |
| 58 | `create_edit_goal_openfinance` | PNG+HTML | Planning / Goals | PlanningDialogs.kt / SavingsGoalsEngine.kt | **Partial** | Contribute live; withdrawGoalContribution API not yet button-wired |
| 59 | `credit_card_details_openfinance` | PNG+HTML | Cards | PlanningScreen.kt / CardStatementsSheets.kt / CreditCardEngine.kt | **Partial** | Dialogs/sheets integrated inside Planning & Settings |
| 60 | `credit_cards_overview_openfinance` | PNG+HTML | Cards | PlanningScreen.kt -> Cards tab | **Core Match (Expressive)** | Live-verified on A009P (Millennia/Amazon Pay cards, limits, dues) |
| 61 | `credit_utilization_analysis_openfinance` | PNG+HTML | Cards / Insights | InsightsScreen.kt (FinancialIntelligenceEngine) | **Partial** | Utilization bps shown in Intelligence card; no standalone screen |
| 62 | `currency_locale_setup_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 63 | `data_collection_diagnostics_openfinance` | PNG+HTML | Settings / Data | SettingsScreen.kt (Demo reset / Wipe) | **Missing (Standalone)** | No dedicated cache/storage-usage analytics sub-screen |
| 64 | `data_deletion_complete_openfinance` | PNG+HTML | Settings / Reset | SettingsScreen.kt -> ConfirmDestructiveDialog | **Partial** | Reset/clear confirmation exists; no post-delete completion screen |
| 65 | `data_export_overview_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt -> Import & Export | **Core Match (Code)** | CSV/JSON/PDF/OFBAK SAF import/export integrated |
| 66 | `data_import_overview_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt -> Import & Export | **Core Match (Code)** | CSV/JSON/PDF/OFBAK SAF import/export integrated |
| 67 | `data_ownership_overview_openfinance` | PNG+HTML | Privacy / Security | SettingsScreen.kt -> Security & Backups | **Partial** | hideBalances + FLAG_SECURE + SQLCipher live; fewer separate info screens |
| 68 | `data_storage_explanation_openfinance` | PNG+HTML | Privacy / Security | SettingsScreen.kt -> Security & Backups | **Partial** | hideBalances + FLAG_SECURE + SQLCipher live; fewer separate info screens |
| 69 | `debt_commitments_openfinance` | PNG+HTML | Loans | PlanningScreen.kt / PlanningDialogs.kt / LoanEngine.kt | **Partial** | Combined in Loans tab & Schedule/Prepay simulator sheet |
| 70 | `delete_confirmation_openfinance` | PNG+HTML | Transactions / Global | ConfirmDestructiveDialog | **Core Match** | Reused across Activity, Planning, Settings |
| 71 | `delete_financial_records_openfinance` | PNG+HTML | Settings / Reset | SettingsScreen.kt -> ConfirmDestructiveDialog | **Partial** | Reset/clear confirmation exists; no post-delete completion screen |
| 72 | `document_import_history_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 73 | `document_management_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 74 | `duplicate_records_review_openfinance` | PNG+HTML | Transactions / SMS | ActivityScreen.kt -> Review tab / SmsParserPipeline | **Partial** | Duplicate checks in SMS/Income/Card repayment engines |
| 75 | `edit_transaction_openfinance` | PNG+HTML | Transactions | TransactionEditorDialog.kt | **Core Match** | Edit, category/account change, validation |
| 76 | `emi_details_openfinance` | PNG+HTML | Loans | PlanningScreen.kt / PlanningDialogs.kt / LoanEngine.kt | **Partial** | Combined in Loans tab & Schedule/Prepay simulator sheet |
| 77 | `epf_account_details_openfinance` | PNG+HTML | EPF / EPS | SalaryIncomeSprint4Section.kt -> EPF/EPS tab / EpfoPassbookParser | **Core Match (Expressive)** | Live-verified 3 separate buckets; zero fabricated balances |
| 78 | `epf_contribution_details_openfinance` | PNG+HTML | EPF / EPS | SalaryIncomeSprint4Section.kt -> EPF/EPS tab / EpfoPassbookParser | **Core Match (Expressive)** | Live-verified 3 separate buckets; zero fabricated balances |
| 79 | `epf_contribution_history_openfinance` | PNG+HTML | EPF / EPS | SalaryIncomeSprint4Section.kt -> EPF/EPS tab / EpfoPassbookParser | **Core Match (Expressive)** | Live-verified 3 separate buckets; zero fabricated balances |
| 80 | `epf_overview_openfinance` | PNG+HTML | EPF / EPS | SalaryIncomeSprint4Section.kt -> EPF/EPS tab / EpfoPassbookParser | **Core Match (Expressive)** | Live-verified 3 separate buckets; zero fabricated balances |
| 81 | `existing_data_import_choice_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 82 | `export_complete_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 83 | `export_configuration_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 84 | `export_format_selection_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 85 | `export_options_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 86 | `export_preview_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 87 | `export_progress_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 88 | `file_access_permission_explanation_openfinance` | PNG+HTML | Onboarding / Permissions | SAF system picker | **Partial** | Uses Android SAF directly (no broad storage prompt) |
| 89 | `financial_calendar_openfinance` | PNG+HTML | Planning / Calendar | PlanningScreen.kt -> Calendar tab | **Core Match (Polish)** | Live-verified on A009P; minor AI FAB overlap on 4th event row |
| 90 | `financial_event_details_openfinance` | PNG+HTML | Planning / Calendar | PlanningScreen.kt (inline day panel) | **Partial** | Inline selected-day summary instead of separate detail route |
| 91 | `financial_health_details_openfinance` | PNG+HTML | Insights / Health | InsightsScreen.kt -> Health tab | **Core Match (Code)** | Honest Insufficient-data guard added in Sprint 5 |
| 92 | `financial_health_overview_openfinance` | PNG+HTML | Insights / Health | InsightsScreen.kt -> Health tab | **Core Match (Code)** | Honest Insufficient-data guard added in Sprint 5 |
| 93 | `financial_opportunities_openfinance` | PNG+HTML | Insights | AiChatSheet.kt / InsightsCareerTab.kt | **Missing (Dedicated)** | No dedicated opportunities screen |
| 94 | `financial_overview_introduction_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 95 | `financial_preferences_openfinance` | PNG+HTML | Settings | SettingsScreen.kt -> Appearance / Notifications | **Partial** | Consolidated inside Settings sub-sections |
| 96 | `financial_terminology_guide_openfinance` | PNG+HTML | Education | Not implemented as standalone guide | **Missing** | Optional in-app educational screen |
| 97 | `first_account_setup_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 98 | `first_budget_setup_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 99 | `first_run_home_dashboard_openfinance` | PNG+HTML | Onboarding | HomeScreen.kt (empty state) | **Partial** | Genuine empty state on Home; no dedicated wizard |
| 100 | `first_savings_goal_setup_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 101 | `getting_started_checklist_openfinance` | PNG+HTML | Education | Not implemented as standalone guide | **Missing** | Optional in-app educational screen |
| 102 | `goal_details_openfinance` | PNG+HTML | Planning / Goals | PlanningDialogs.kt / SavingsGoalsEngine.kt | **Partial** | Contribute live; withdrawGoalContribution API not yet button-wired |
| 103 | `help_getting_started_openfinance` | PNG+HTML | Education | Not implemented as standalone guide | **Missing** | Optional in-app educational screen |
| 104 | `home_dark_openfinance` | PNG+HTML | Home | HomeScreen.kt (dark) | **Partial (Unverified Dark)** | EmeraldDarkColorScheme matches #121413/#7CD4A7; dark visual pass blocked by lockscreen |
| 105 | `home_openfinance` | PNG+HTML | Home | HomeScreen.kt (OpenFinanceRoute.Home) | **Partial (Token Default)** | Live-verified on A009P; Dynamic Color overrides Stitch ivory/green by default; M3 Expressive layout vs minimal Stitch |
| 106 | `import_complete_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 107 | `import_confirmation_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 108 | `import_data_mapping_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 109 | `import_file_analysis_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 110 | `import_payslip_openfinance` | PNG+HTML | Payslips | SalaryIncomeSprint4Section.kt -> Payslips tab | **Core Match (Unverified PDF)** | SAF PDF + password retry + PdfRenderer + Drive sync; real PDF unverified |
| 111 | `import_progress_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 112 | `import_validation_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt / CsvStatementEngine.kt | **Partial** | No standalone multi-step mapping/progress wizard screens |
| 113 | `income_analytics_openfinance` | PNG+HTML | Insights / Savings | InsightsScreen.kt -> Overview / Annual tab | **Partial** | Savings rate & virtual goals live; no separate deep-dive route |
| 114 | `income_sources_openfinance` | PNG+HTML | Income | SalaryIncomeSprint4Section.kt -> Income tab | **Core Match (Expressive)** | Live-verified tab on A009P; Add/Edit/Archive/Schedule/Receipt dialogs |
| 115 | `initial_setup_overview_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 116 | `initial_setup_summary_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 117 | `insights_edge_empty_states_openfinance` | PNG+HTML | Insights / States | StateComponents.kt / EmptyStateCard | **Core Match (Code)** | Honest empty & insufficient-history states across Insights |
| 118 | `insights_openfinance` | PNG+HTML | Insights | InsightsScreen.kt (OpenFinanceRoute.Insights) | **Core Match (Expressive)** | Overview/Categories/Net Worth/Tax/Career/Health + Sprint 5 Intelligence card; dark pass unverified |
| 119 | `loan_details_openfinance` | PNG+HTML | Loans | PlanningScreen.kt / PlanningDialogs.kt / LoanEngine.kt | **Partial** | Combined in Loans tab & Schedule/Prepay simulator sheet |
| 120 | `loan_repayment_analysis_openfinance` | PNG+HTML | Loans | PlanningScreen.kt / PlanningDialogs.kt / LoanEngine.kt | **Partial** | Combined in Loans tab & Schedule/Prepay simulator sheet |
| 121 | `loans_overview_openfinance` | PNG+HTML | Loans | PlanningScreen.kt -> Loans tab | **Core Match (Expressive)** | Live-verified on A009P (Honda City, Education Loan, progress, simulator) |
| 122 | `local_data_setup_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 123 | `manage_backup_files_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 124 | `merchant_analysis_openfinance` | PNG+HTML | Insights / Spending | InsightsScreen.kt -> Categories & Intelligence card | **Core Match (Code)** | Split/refund-aware + Sprint 5 spike alerts; dark pass unverified |
| 125 | `money_lent_borrowed_openfinance` | PNG+HTML | Planning / IOUs | ActivityScreen.kt -> IOUs tab / IouEngine.kt | **Partial** | Live-verified empty state; settlePersonDebtWithInterest API ready |
| 126 | `monthly_financial_report_openfinance` | PNG+HTML | Reports | ReportEngine.kt / PdfReportGenerator.kt | **Partial** | Monthly/Annual PDF + Date-Range CSV export; no standalone preview screen |
| 127 | `monthly_salary_details_openfinance` | PNG+HTML | Salary | SettingsScreen.kt / InsightsCareerTab.kt | **Partial** | Revision delta badges & milestones live; no standalone compare screen |
| 128 | `net_worth_history_openfinance` | PNG+HTML | Insights / Net Worth | InsightsInvestmentsAndTax.kt -> Net Worth tab | **Core Match (Code)** | Real breakdown + Sprint 5 honest history; dark pass unverified |
| 129 | `net_worth_overview_openfinance` | PNG+HTML | Insights / Net Worth | InsightsInvestmentsAndTax.kt -> Net Worth tab | **Core Match (Code)** | Real breakdown + Sprint 5 honest history; dark pass unverified |
| 130 | `notification_permission_explanation_openfinance` | PNG+HTML | Onboarding / Permissions | SettingsScreen.kt -> Permissions | **Partial** | Managed in Settings Permissions & SMS consent dialog |
| 131 | `notification_privacy_settings_openfinance` | PNG+HTML | Settings | SettingsScreen.kt -> Appearance / Notifications | **Partial** | Consolidated inside Settings sub-sections |
| 132 | `offline_mode_introduction_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 133 | `onboarding_completion_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 134 | `onboarding_completion_summary_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 135 | `onboarding_introduction_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 136 | `onboarding_privacy_states_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 137 | `optional_permissions_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 138 | `payslip_comparison_openfinance` | PNG+HTML | Payslips | SalaryIncomeSprint4Section.kt / SalarySlips.kt | **Partial** | Search/filter/review live; comparison view not standalone |
| 139 | `payslip_details_openfinance` | PNG+HTML | Payslips | SalaryIncomeSprint4Section.kt / SalarySlips.kt | **Partial** | Search/filter/review live; comparison view not standalone |
| 140 | `payslip_discovery_openfinance` | PNG+HTML | Payslips | SalaryIncomeSprint4Section.kt / SalarySlips.kt | **Partial** | Search/filter/review live; comparison view not standalone |
| 141 | `payslip_document_preview_openfinance` | PNG+HTML | Payslips | SalaryIncomeSprint4Section.kt -> Payslips tab | **Core Match (Unverified PDF)** | SAF PDF + password retry + PdfRenderer + Drive sync; real PDF unverified |
| 142 | `payslip_library_openfinance` | PNG+HTML | Payslips | SalaryIncomeSprint4Section.kt / SalarySlips.kt | **Partial** | Search/filter/review live; comparison view not standalone |
| 143 | `payslips_overview_openfinance` | PNG+HTML | Payslips | SalaryIncomeSprint4Section.kt -> Payslips tab | **Core Match (Unverified PDF)** | SAF PDF + password retry + PdfRenderer + Drive sync; real PDF unverified |
| 144 | `permission_status_openfinance` | PNG+HTML | Permissions | SettingsScreen.kt -> Permissions / SmsConsentDialog | **Core Match (Live SMS)** | SMS consent dialog live-verified on A009P |
| 145 | `permissions_overview_openfinance` | PNG+HTML | Permissions | SettingsScreen.kt -> Permissions / SmsConsentDialog | **Core Match (Live SMS)** | SMS consent dialog live-verified on A009P |
| 146 | `person_details_openfinance` | PNG+HTML | Planning / IOUs | ActivityScreen.kt -> IOUs tab / IouEngine.kt | **Partial** | Live-verified empty state; settlePersonDebtWithInterest API ready |
| 147 | `personal_data_management_openfinance` | PNG+HTML | Settings / Data | SettingsScreen.kt (Demo reset / Wipe) | **Missing (Standalone)** | No dedicated cache/storage-usage analytics sub-screen |
| 148 | `personal_preferences_openfinance` | PNG+HTML | Settings | SettingsScreen.kt -> Appearance / Notifications | **Partial** | Consolidated inside Settings sub-sections |
| 149 | `planning_openfinance` | PNG+HTML | Planning | PlanningScreen.kt (OpenFinanceRoute.Planning) | **Core Match (Expressive)** | Live-verified all 6 tabs (Budgets/Cards/Loans/Goals/Bills/Calendar); minor AI FAB overlap on Calendar |
| 150 | `privacy_data_ownership_openfinance` | PNG+HTML | Privacy / Security | SettingsScreen.kt -> Security & Backups | **Partial** | hideBalances + FLAG_SECURE + SQLCipher live; fewer separate info screens |
| 151 | `privacy_first_introduction_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 152 | `privacy_preferences_openfinance` | PNG+HTML | Privacy / Security | SettingsScreen.kt -> Security & Backups | **Partial** | hideBalances + FLAG_SECURE + SQLCipher live; fewer separate info screens |
| 153 | `privacy_security_overview_openfinance` | PNG+HTML | Privacy / Security | SettingsScreen.kt -> Security & Backups | **Partial** | hideBalances + FLAG_SECURE + SQLCipher live; fewer separate info screens |
| 154 | `reconciliation_details_openfinance` | PNG+HTML | Reconciliation | SalaryIncomeSprint4Section.kt -> Reconcile tab | **Core Match (Polish Fixed)** | Live-verified shortfall detection; truncation fix pending dark-mode re-check |
| 155 | `reconciliation_history_openfinance` | PNG+HTML | Reconciliation | SalaryIncomeSprint4Section.kt -> Reconcile tab | **Core Match (Polish Fixed)** | Live-verified shortfall detection; truncation fix pending dark-mode re-check |
| 156 | `record_lending_or_borrowing_openfinance` | PNG+HTML | Planning / IOUs | ActivityScreen.kt -> IOUs tab / IouEngine.kt | **Partial** | Live-verified empty state; settlePersonDebtWithInterest API ready |
| 157 | `record_repayment_openfinance` | PNG+HTML | Planning / IOUs | ActivityScreen.kt -> IOUs tab / IouEngine.kt | **Partial** | Live-verified empty state; settlePersonDebtWithInterest API ready |
| 158 | `record_transaction_openfinance` | PNG+HTML | Transactions | TransactionEditorDialog.kt | **Core Match** | Supports all types, validation, dynamic CTA |
| 159 | `record_your_first_transaction_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 160 | `recovery_information_openfinance` | PNG+HTML | Security / App Lock | AppLockOverlay.kt / MainActivity.kt / Settings | **Core Match (Code)** | 4-digit PIN, decoy PIN, lockout, 30s auto-lock, fail-closed recovery |
| 161 | `recurring_payment_details_openfinance` | PNG+HTML | Planning / Bills | PlanningDialogs.kt / RecurringPaymentsEngine.kt | **Partial** | executeRecurringPayment API ready; UI button pending |
| 162 | `recurring_payments_openfinance` | PNG+HTML | Planning / Bills | PlanningScreen.kt -> Bills tab | **Core Match (Expressive)** | Live-verified on A009P (House Rent, Track/Ignore/Link) |
| 163 | `repayment_schedule_openfinance` | PNG+HTML | Loans | PlanningScreen.kt / PlanningDialogs.kt / LoanEngine.kt | **Partial** | Combined in Loans tab & Schedule/Prepay simulator sheet |
| 164 | `report_preview_openfinance` | PNG+HTML | Reports | ReportEngine.kt / PdfReportGenerator.kt | **Partial** | Monthly/Annual PDF + Date-Range CSV export; no standalone preview screen |
| 165 | `reports_overview_openfinance` | PNG+HTML | Reports | ReportEngine.kt / PdfReportGenerator.kt | **Partial** | Monthly/Annual PDF + Date-Range CSV export; no standalone preview screen |
| 166 | `reset_application_openfinance` | PNG+HTML | Settings / Reset | SettingsScreen.kt -> ConfirmDestructiveDialog | **Partial** | Reset/clear confirmation exists; no post-delete completion screen |
| 167 | `restore_complete_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 168 | `restore_confirmation_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 169 | `restore_conflict_resolution_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt / Sprint01Dialogs.kt / OfbakArchiveManager | **Core Match (Live Export)** | .ofbak export dialog live-verified (min 8 chars); .pwbackup & Drive preserved |
| 170 | `restore_overview_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 171 | `restore_preview_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt / Sprint01Dialogs.kt / OfbakArchiveManager | **Core Match (Live Export)** | .ofbak export dialog live-verified (min 8 chars); .pwbackup & Drive preserved |
| 172 | `restore_progress_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 173 | `resume_setup_reminder_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 174 | `review_stored_information_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 175 | `salary_breakdown_openfinance` | PNG+HTML | Salary | CreateSalarySheet / SalaryComponentsDialog | **Core Match (Unverified Dialog)** | Component editor added in Sprint 5; dialog unverified on device |
| 176 | `salary_comparison_openfinance` | PNG+HTML | Salary | SettingsScreen.kt / InsightsCareerTab.kt | **Partial** | Revision delta badges & milestones live; no standalone compare screen |
| 177 | `salary_configuration_openfinance` | PNG+HTML | Salary | CreateSalarySheet / SalaryComponentsDialog | **Core Match (Unverified Dialog)** | Component editor added in Sprint 5; dialog unverified on device |
| 178 | `salary_credit_matching_openfinance` | PNG+HTML | Reconciliation | SalaryIncomeSprint4Section.kt -> Reconcile tab | **Core Match (Polish Fixed)** | Live-verified shortfall detection; truncation fix pending dark-mode re-check |
| 179 | `salary_history_openfinance` | PNG+HTML | Salary | SettingsScreen.kt / InsightsCareerTab.kt | **Partial** | Revision delta badges & milestones live; no standalone compare screen |
| 180 | `salary_overview_openfinance` | PNG+HTML | Salary | SettingsScreen.kt -> Salary & Income (Salary tab) | **Core Match (Expressive)** | Live-verified on A009P (+15% delta, Emp/Empr/EPS lines) |
| 181 | `salary_reconciliation_openfinance` | PNG+HTML | Reconciliation | SalaryIncomeSprint4Section.kt -> Reconcile tab | **Core Match (Polish Fixed)** | Live-verified shortfall detection; truncation fix pending dark-mode re-check |
| 182 | `savings_analytics_openfinance` | PNG+HTML | Insights / Savings | InsightsScreen.kt -> Overview / Annual tab | **Partial** | Savings rate & virtual goals live; no separate deep-dive route |
| 183 | `savings_goals_openfinance` | PNG+HTML | Planning / Goals | PlanningScreen.kt -> Goals tab | **Core Match (Expressive)** | Live-verified on A009P (Ladakh Bike Trip, Emergency Fund) |
| 184 | `search_filters_openfinance` | PNG+HTML | Transactions | ActivityScreen.kt -> Filters | **Core Match** | Live-verified Type/Sort/Source/Account/Date filters |
| 185 | `select_backup_to_restore_openfinance` | PNG+HTML | Backup & Restore | SettingsScreen.kt -> Security & Backups | **Partial** | Consolidated single Settings section (no backup history/storage sub-screens) |
| 186 | `select_import_file_openfinance` | PNG+HTML | Import / Export | SettingsScreen.kt -> Import & Export | **Core Match (Code)** | CSV/JSON/PDF/OFBAK SAF import/export integrated |
| 187 | `sensitive_content_protection_openfinance` | PNG+HTML | Privacy / Security | SettingsScreen.kt -> Security & Backups | **Partial** | hideBalances + FLAG_SECURE + SQLCipher live; fewer separate info screens |
| 188 | `settings_openfinance` | PNG+HTML | Settings | SettingsScreen.kt (OpenFinanceRoute.Settings) | **Core Match (Expressive)** | Live-verified on A009P; consolidated Settings hub |
| 189 | `setup_progress_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 190 | `spending_overview_openfinance` | PNG+HTML | Insights / Spending | InsightsScreen.kt -> Categories & Intelligence card | **Core Match (Code)** | Split/refund-aware + Sprint 5 spike alerts; dark pass unverified |
| 191 | `storage_cleanup_confirmation_openfinance` | PNG+HTML | Settings / Data | SettingsScreen.kt (Demo reset / Wipe) | **Missing (Standalone)** | No dedicated cache/storage-usage analytics sub-screen |
| 192 | `storage_data_usage_openfinance` | PNG+HTML | Settings / Data | SettingsScreen.kt (Demo reset / Wipe) | **Missing (Standalone)** | No dedicated cache/storage-usage analytics sub-screen |
| 193 | `top_unusual_spending_openfinance` | PNG+HTML | Insights / Spending | InsightsScreen.kt -> Categories & Intelligence card | **Core Match (Code)** | Split/refund-aware + Sprint 5 spike alerts; dark pass unverified |
| 194 | `transaction_categories_openfinance` | PNG+HTML | Transactions | ActivityScreen.kt -> Categories tab | **Core Match** | Category list & management |
| 195 | `transaction_detail_openfinance` | PNG+HTML | Transactions | ActivityDebtsAndInspect.kt | **Core Match** | Live-verified Inspect sheet (Duplicate/Track IOU/Edit/Delete) |
| 196 | `transaction_history_openfinance` | PNG+HTML | Transactions | ActivityScreen.kt -> Transactions tab | **Core Match** | Live-verified Room-backed LazyColumn with stable keys |
| 197 | `transaction_sources_openfinance` | PNG+HTML | Transactions | ActivityScreen.kt -> Review / Source filter | **Partial** | Source filter chips + SMS review queue |
| 198 | `understanding_budgets_openfinance` | PNG+HTML | Education | Not implemented as standalone guide | **Missing** | Optional in-app educational screen |
| 199 | `understanding_cash_flow_openfinance` | PNG+HTML | Education | Not implemented as standalone guide | **Missing** | Optional in-app educational screen |
| 200 | `understanding_credit_utilization_openfinance` | PNG+HTML | Education | Not implemented as standalone guide | **Missing** | Optional in-app educational screen |
| 201 | `understanding_financial_insights_openfinance` | PNG+HTML | Education | Not implemented as standalone guide | **Missing** | Optional in-app educational screen |
| 202 | `understanding_net_worth_openfinance` | PNG+HTML | Education | Not implemented as standalone guide | **Missing** | Optional in-app educational screen |
| 203 | `welcome_to_openfinance_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
| 204 | `welcome_to_your_dashboard_openfinance` | PNG+HTML | Onboarding | Not implemented (no wizard route) | **Missing** | App launches directly to Home/Lock |
