# Audit evidence

*Read-only audit, 2027-01-02. Original app: commit `faefebe` (v1.0.52, 2026-12-28). Current app: `9ecb450` on `stitch_revamp`.*

> **Update, 2027-01-03:** the archive was replaced by one with 224 folders. This report describes the earlier one with 204, all of which are still included. See [the review](STITCH_UPDATE_REVIEW.md).

## Baseline

- **`faefebe`**, 2026-12-28, is where `stitch_revamp` leaves `master`, and the code of the released v1.0.52.
- The next commit, `6791c6a` of 2026-12-29, says "Stitch theme" in its message. The files in the archive are dated the same day.
- No Markdown or Kotlin file of the baseline mentions Stitch.
- Visual work began in `f12e580` on 2026-12-30. Commits `6791c6a` and `4a82287` already added salary, income, EPF and onboarding pages, so a later baseline would count those as original.

## Method

1. The baseline was exported to a folder outside the repository. Every `@Composable` was listed, then every dialog, sheet, menu, picker and system call. The visible text and branches of each screen file were read, and each composable was checked for callers.
2. The text of all 204 Stitch HTML files was extracted and searched. The designs nearest to each original screen were read.
3. The current code was searched for each original function, and for the use of Stitch or older components.
4. Saved screenshots with sample data were looked at again for about 20 pages.
5. A script wrote the five reports from one list. It checks that each source line and Stitch folder exists, and that each entry appears in the inventory and the matrix.

## Routes in the original app

`Home`, `Activity`, `Insights`, `Planning`, `Settings` in `ui/navigation/OpenFinanceRoutes.kt`. Inner tabs: 4 in Activity, 6 in Insights, 6 in Planning, 13 areas in Settings.

## Original files the entries come from (26)

- `MainActivity.kt`: SYS-05
- `platform/notifications/AlertNotificationHelper.kt`: SYS-09
- `platform/widgets/OpenFinanceWidgets.kt`: WID-01, WID-02, WID-03, WID-04
- `ui/AppLockOverlay.kt`: LCK-01
- `ui/ReleaseSheets.kt`: UPD-01, UPD-02
- `ui/components/TransactionEditorDialog.kt`: ACT-06
- `ui/screens/activity/ActivityDebtsAndInspect.kt`: ACT-05, ACT-12, ACT-13
- `ui/screens/activity/ActivityScreen.kt`: ACT-01, ACT-02, ACT-03, ACT-07, ACT-08, ACT-09, ACT-10, ACT-14, CNF-01, CNF-02, CNF-03
- `ui/screens/activity/LearnedRulesSection.kt`: ACT-04, ACT-11
- `ui/screens/home/HomeScreen.kt`: HOM-01, HOM-02
- `ui/screens/insights/AiChatSheet.kt`: AIC-01, AIC-02, CNF-05, SYS-02
- `ui/screens/insights/InsightsCareerTab.kt`: INS-05
- `ui/screens/insights/InsightsInvestmentsAndTax.kt`: INS-03, INS-04, INS-07, INS-08, INS-09
- `ui/screens/insights/InsightsScreen.kt`: INS-01, INS-02, INS-06, INS-10, CNF-04
- `ui/screens/planning/CreditScoreSheet.kt`: PLN-20, PLN-21
- `ui/screens/planning/PlanningDialogs.kt`: PLN-07, PLN-08, PLN-10, PLN-11, PLN-12, PLN-13, PLN-14, PLN-16, PLN-17, PLN-18
- `ui/screens/planning/PlanningP1Sheets.kt`: PLN-15
- `ui/screens/planning/PlanningScreen.kt`: PLN-01, PLN-02, PLN-03, PLN-04, PLN-05, PLN-06, PLN-22, PLN-23, CNF-06, CNF-07, CNF-08, CNF-09, CNF-10
- `ui/screens/planning/PlanningSmartSheets.kt`: PLN-09, PLN-19, SYS-06
- `ui/screens/settings/AutomaticSyncSection.kt`: SET-15, SET-31
- `ui/screens/settings/CardStatementsSheets.kt`: SET-19, SET-20
- `ui/screens/settings/ConnectedAppsSection.kt`: SET-10, SET-32, SET-33, CNF-14
- `ui/screens/settings/InsuranceVaultSection.kt`: SET-06, SET-34
- `ui/screens/settings/LocalMcpServerCard.kt`: SET-11
- `ui/screens/settings/SettingsDialogs.kt`: SET-18, SET-22, SET-23
- `ui/screens/settings/SettingsScreen.kt`: SET-01, SET-02, SET-03, SET-04, SET-05, SET-07, SET-08, SET-09, SET-12, SET-13, SET-14, SET-16, SET-17, SET-21, SET-24, SET-25, SET-26, SET-27, SET-28, SET-29, SET-30, CNF-11, CNF-12, CNF-13, SYS-01, SYS-03, SYS-04, SYS-07, SYS-08

## Words searched in the 204 designs

| Subject | Designs | Where |
|---|---|---|
| AI, assistant or chat | 0 | None |
| API key | 0 | None |
| Splitup | 0 | None |
| MCP | 0 | None |
| Widget | 0 | None |
| Decoy | 0 | None |
| Tax regime or 80C | 0 | None |
| Insurance | 2 | `cash_flow_overview`, `net_worth_history` |
| Warranty | 0 | None |
| Update or what's new | 0 | None |
| Simulator or probability | 0 | None |
| WhatsApp or *99# | 0 | None |
| PDF password or date of birth | 0 | None |
| Credit score | 1 | `financial_health_overview` |
| Gmail | 3 | `import_payslip`, `payslip_discovery`, `payslips_overview` |

A word alone settles nothing. The designs found were read: for example, "credit score" appears only in a note that the health score is not one, and "insurance" only in sample data.

## Stitch archive

`stitch_openfinance_android_redesign.zip`: 204 folders, 204 HTML files, 203 pictures (`backup_portability_states` has none) and the design system. 78 folders are matched to an original screen:

`account_details`, `accounts_overview`, `activity`, `add_contribution`, `add_edit_card`, `add_edit_loan`, `add_edit_pf_information`, `add_edit_recurring_payment`, `app_lock_preferences`, `app_lock_screen`, `application_permissions_manager`, `asset_liability_breakdown`, `asset_liability_details`, `automatic_backup_settings`, `backup_encryption_setup`, `backup_password_confirmation`, `backup_restore_overview`, `budget_details`, `budgets_overview`, `card_activity_payments`, `card_statements_billing`, `cash_flow_overview`, `category_breakdown`, `category_spending_details`, `confirm_app_pin`, `create_app_pin`, `create_edit_budget`, `create_edit_goal`, `credit_card_details`, `credit_cards_overview`, `data_export_overview`, `data_import_overview`, `duplicate_records_review`, `edit_transaction`, `emi_details`, `epf_contribution_history`, `epf_overview`, `export_format_selection`, `export_options`, `financial_calendar`, `financial_health_details`, `financial_health_overview`, `first_run_home_dashboard`, `goal_details`, `home`, `home_dark`, `insights`, `loan_details`, `loans_overview`, `money_lent_borrowed`, `monthly_salary_details`, `net_worth_overview`, `notification_privacy_settings`, `payslip_discovery`, `payslip_document_preview`, `permission_status`, `person_details`, `personal_preferences`, `record_lending_or_borrowing`, `record_repayment`, `record_transaction`, `recurring_payment_details`, `recurring_payments`, `repayment_schedule`, `reports_overview`, `salary_configuration`, `salary_overview`, `salary_reconciliation`, `savings_goals`, `search_filters`, `select_import_file`, `sensitive_content_protection`, `settings`, `spending_overview`, `transaction_categories`, `transaction_detail`, `transaction_history`, `transaction_sources`

The other 126 are more detailed pages, pages for functions added later, or guides:

`account_balance_history`, `account_transactions`, `add_edit_account`, `add_edit_income_source`, `add_edit_reminder`, `add_your_first_account`, `additional_income_details`, `annual_financial_summary`, `annual_pf_summary`, `app_lock_introduction`, `authentication_recovery`, `automatic_lock_settings`, `backup_data_selection`, `backup_destination_selection`, `backup_details`, `backup_history`, `backup_portability_states`, `backup_preferences`, `backup_progress`, `backup_reminder_settings`, `backup_security_settings`, `backup_storage_details`, `backup_verification`, `biometric_setup`, `budget_alerts`, `budget_history`, `cash_flow_details`, `cash_flow_history`, `clear_application_cache`, `create_backup`, `credit_utilization_analysis`, `currency_locale_setup`, `data_collection_diagnostics`, `data_deletion_complete`, `data_ownership_overview`, `data_storage_explanation`, `debt_commitments`, `delete_confirmation`, `delete_financial_records`, `document_import_history`, `document_management`, `epf_account_details`, `epf_contribution_details`, `existing_data_import_choice`, `export_complete`, `export_configuration`, `export_preview`, `export_progress`, `file_access_permission_explanation`, `financial_event_details`, `financial_opportunities`, `financial_overview_introduction`, `financial_preferences`, `financial_terminology_guide`, `first_account_setup`, `first_budget_setup`, `first_savings_goal_setup`, `getting_started_checklist`, `help_getting_started`, `import_complete`, `import_confirmation`, `import_data_mapping`, `import_file_analysis`, `import_payslip`, `import_progress`, `import_validation`, `income_analytics`, `income_sources`, `initial_setup_overview`, `initial_setup_summary`, `insights_edge_empty_states`, `loan_repayment_analysis`, `local_data_setup`, `manage_backup_files`, `merchant_analysis`, `monthly_financial_report`, `net_worth_history`, `notification_permission_explanation`, `offline_mode_introduction`, `onboarding_completion`, `onboarding_completion_summary`, `onboarding_introduction`, `onboarding_privacy_states`, `optional_permissions`, `payslip_comparison`, `payslip_details`, `payslip_library`, `payslips_overview`, `permissions_overview`, `personal_data_management`, `planning`, `privacy_data_ownership`, `privacy_first_introduction`, `privacy_preferences`, `privacy_security_overview`, `reconciliation_details`, `reconciliation_history`, `record_your_first_transaction`, `recovery_information`, `report_preview`, `reset_application`, `restore_complete`, `restore_confirmation`, `restore_conflict_resolution`, `restore_overview`, `restore_preview`, `restore_progress`, `resume_setup_reminder`, `review_stored_information`, `salary_breakdown`, `salary_comparison`, `salary_credit_matching`, `salary_history`, `savings_analytics`, `select_backup_to_restore`, `setup_progress`, `storage_cleanup_confirmation`, `storage_data_usage`, `top_unusual_spending`, `understanding_budgets`, `understanding_cash_flow`, `understanding_credit_utilization`, `understanding_financial_insights`, `understanding_net_worth`, `welcome_to`, `welcome_to_your_dashboard`

## Limits

- **No app was started and no phone was used.** Current looks come from earlier screenshots and the code. Entries without a picture are marked "not visually verified" or "older look" from the code.
- **The 204 designs were searched as text; only part of them was looked at as pictures.** Something drawn only as an image could have been missed.
- **The original app was read as code.** It was not run. The repository has six pictures of it, in `docs/screenshots/`.
- "Same functions" means the code for the function is present and reachable. Functions were not tested again.
- Counting is partly judgement: another reviewer could split or join a few entries. The rules used are in the inventory.
