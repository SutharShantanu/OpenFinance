# Sprint 10: Onboarding, guides and supporting screens

2026-12-31. Branch `stitch_revamp`, debug build, Android emulator 1080×2400, sample data only. This is a UI milestone, not a release certification.

## Result

| | Before | After |
|---|---:|---:|
| Implemented and visually verified | 102 | 150 |
| Implemented but not visually verified | 5 | 2 |
| Partially implemented | 66 | 47 |
| Missing | 30 | 0 |
| Not applicable (before: no reference image) | 1 | 5 |
| Tests | 319 | 334 |

48 screens were verified in this sprint: 45 new ones and three from Sprint 9. Each was compared with its Stitch image; the pairs are in [stitch_audit/sprint10_onboarding](stitch_audit/sprint10_onboarding/) as Stitch, light, dark.

## What is new

- **First run.** A four-step introduction, a guided setup in which every page can be skipped, and forms for a first account, entry, budget and goal. It continues where it was after the app is closed. It appears by itself only for an empty ledger, so an upgrade never shows it. It replaces the four-step dialog.
- **Permissions.** Each one is explained before Android asks. Refusing leads on, and once Android no longer asks, the page offers its settings.
- **Help.** Five guides, ten definitions, a checklist ticked from real records, and the introduction to replay.
- **Privacy.** An overview, a permissions manager, data ownership, and what leaves the phone when.
- **Opportunities.** Overspent budgets, unusual spending, card use above 30%, a loan this month's surplus covers, cash below three months of spending, missing payslips. All from the user's own records, with the figures behind them.
- **Backup reminders.** Every 7, 14 or 30 days, after 50 entries or after new payslips. On Home, and as a notification at most once a week. Off by default. A reminder never makes a backup.
- **Hide amounts in notifications.** Off by default.

## Problems found and fixed

| Problem | Fix |
|---|---|
| Choosing the backup's version of an account in a merge could leave a balance that neither side had. In the test, ₹4,800 would have become −₹26,65,170 | The last page before a restore lists every balance that changes, before and after. It waits until they are worked out |
| The conflict page showed equal lines for records that differ | It shows the balance, payee and category |
| Setting a PIN during the first run locked the user out at once | The app stays open until it is left |
| Screenshot blocking did not reach a full-screen page that was already open | It does now |

## Kept as before

Sample data, finding accounts in bank messages, the SMS consent dialog and all Settings sections stay. No database change: schema 11, no migration. Backup format unchanged. New settings are stored apart and default to off. No existing test was removed; `DataScreensTest` now waits for the main thread, and two tests got a changed constructor call.

## Checks

| Check | Result | How |
|---|---|---|
| Upgrade over existing data: no introduction, all figures equal | PASS | Emulator, debug build over the Sprint 9 debug build |
| Full first run with a PIN, first account, entry and budget | PASS | Emulator |
| App closed in the middle of setup, then continued | PASS | Emulator |
| SMS and notifications refused, asked again, blocked | PASS | Emulator |
| Permission withdrawn later in Android's settings | Status is read again on return; not tried on the emulator | |
| Import of 6,000 rows, progress shown, about 20 s | PASS | Emulator |
| Restore conflict, one record chosen, progress, 1 record restored and 6,079 kept | PASS | Emulator |
| Balance warning equals the real result, for Merge and Replace | PASS | Unit test |
| Guides change no records | PASS | UI test |
| 100%, 130% and 175% text: every guide page opens, has a heading, every control has a name and 48dp height | PASS | UI test; 175% also seen on the emulator |
| Keyboard only: focus visible, open, fill in, save, go back | PASS | Emulator, checklist and account form |
| Tablet, 2560×1600 landscape | PASS for Home, introduction, account form, Help, Opportunities and Backup & data | Emulator |
| TalkBack | PARTLY. It starts on the first control, and the reading order in the accessibility tree is right. A spoken walk was not possible with injected gestures | Emulator |
| Backup reminder as a real notification | NOT TESTED on the emulator; the rule is unit tested and Home shows it | |
| Android lint | 2 errors, both `NonObservableLocale` in `CardStatementsSheets.kt` and older than this sprint; none in new code | `lintDebug` |

Full suite: 334 of 334 tests pass. The debug build succeeds. The repository has no code formatter configured.

## Screens

| Stitch screen | Compose | Path | Light | Dark | Differences |
|---|---|---|---|---|---|
| `welcome_to_openfinance` | IntroPages.kt (WelcomePage) | First run, or Help → Replay the introduction | Yes | Yes | none found |
| `onboarding_introduction` | IntroPages.kt (HowPage) | Introduction, step 2 | Yes | Yes | Row about bank messages added, since the app offers them |
| `financial_overview_introduction` | IntroPages.kt (VisibilityPage) | Introduction, step 3 | Yes | Yes | Icons on the left |
| `privacy_first_introduction` | IntroPages.kt (PrivateByDesignPage) | Introduction, step 4 | Yes | Yes | Names the optional online features |
| `onboarding_completion` | IntroPages.kt (ReadyPage) | After the introduction | Yes | Yes | none found |
| `initial_setup_overview` | IntroPages.kt (SetupPage) | Configure preferences | Yes | Yes | Permissions and app lock rows added |
| `personal_preferences` | IntroPages.kt (PersonalPage) | Help → Replay the introduction → Initial setup → Personal preferences | Yes | Yes | No display name: the app stores none. Hide balances added |
| `currency_locale_setup` | IntroPages.kt (CurrencyPage) | Help → Replay the introduction → Initial setup → Currency & locale | Yes | Yes | Shown, not editable: the app supports rupees and one date format only |
| `financial_preferences` | IntroPages.kt (FinancialPage) | Help → Replay the introduction → Initial setup → Financial preferences | Yes | Yes | Shown, not editable: month start and April to March year are fixed; salary timing is set per salary |
| `initial_setup_summary` | IntroPages.kt (SummaryPage) | Guided setup | Yes | Yes | Theme row added |
| `local_data_setup` | IntroPages.kt (LocalSetupPage) | Help → Replay the introduction → Initial setup → Local storage & import | Yes | Yes | none found |
| `offline_mode_introduction` | IntroPages.kt (OfflinePage) | Help → Offline capabilities | Yes | Yes | Lists what needs internet too |
| `existing_data_import_choice` | IntroPages.kt (StartingDataPage) | Welcome → Restore or import existing data | Yes | Yes | Leads into the real restore and import pages |
| `add_your_first_account` | IntroPages.kt (FirstAccountPage) | Checklist → Add your first account | Yes | Yes | Underlined fields of the design system instead of boxes |
| `record_your_first_transaction` | IntroPages.kt (FirstEntryPage) | Checklist → Record your first transaction | Yes | No | Account field added; category may be left open |
| `first_budget_setup` | IntroPages.kt (FirstBudgetPage) | Checklist → Create a monthly budget | Yes | No | none found |
| `first_savings_goal_setup` | IntroPages.kt (FirstGoalPage) | Checklist → Set a savings goal | Yes | No | Time to reach it added: goals need a date |
| `app_lock_introduction` | PrivacyPages.kt (LockIntroPage) | Guided setup | Yes | Yes | PIN has 4 digits only |
| `optional_permissions` | PrivacyPages.kt (OptionalAccessPage) | Permissions → Fingerprint and other access | Yes | Yes | Lists every other permission the app can ask for |
| `permissions_overview` | PrivacyPages.kt (PermissionsPage) | Guided setup | Yes | Yes | Bank messages row added |
| `notification_permission_explanation` | PrivacyPages.kt (NotificationsPage) | Permissions → Notifications | Yes | Yes | States for refused and blocked added |
| `file_access_permission_explanation` | PrivacyPages.kt (FilesPage) | Permissions → Files and folders | Yes | Yes | none found |
| `onboarding_completion_summary` | IntroPages.kt (CompletePage) | End of guided setup | Yes | No | Names the steps still open |
| `welcome_to_your_dashboard` | IntroPages.kt (DashboardWelcomePage) | End of guided setup | Yes | No | Second button opens the checklist |
| `first_run_home_dashboard` | FirstRunHome.kt | Home without records | Yes | No | Sample data and bank message rows kept from before; same top bar as Home |
| `getting_started_checklist` | IntroPages.kt (ChecklistPage) | Help → Getting started checklist | Yes | No | Ticked from real records, so there is no manual tick |
| `setup_progress` | IntroPages.kt (ProgressPage) | Help → Setup progress | Yes | No | Budget and goal rows added |
| `resume_setup_reminder` | IntroPages.kt (ResumePage) | Home → Finish setting up | Yes | Yes | none found |
| `review_stored_information` | StoragePages.kt (InventoryPage) | Backup & data → Storage & personal data → Review stored information | Yes | Yes | App lock is a state, not a count; more record kinds |
| `help_getting_started` | LearnPages.kt (HelpPage) | Settings → Help & getting started | Yes | Yes | No reference gallery; privacy, offline and introduction rows added |
| `financial_terminology_guide` | LearnPages.kt (TermsPage) | Help → Financial terminology guide | Yes | Yes | Ten short definitions added |
| `understanding_net_worth` | LearnPages.kt (LessonPage) | Terminology → guide | Yes | Yes | Section with the rules the app really uses added |
| `understanding_cash_flow` | LearnPages.kt (LessonPage) | Terminology → guide | Yes | Yes | Rules added |
| `understanding_budgets` | LearnPages.kt (LessonPage) | Terminology → guide | Yes | Yes | Says calendar month and alerts from 75%, as the app works; the design says pay cycle and 80% |
| `understanding_credit_utilization` | LearnPages.kt (LessonPage) | Terminology → guide | Yes | Yes | Rules added |
| `understanding_financial_insights` | LearnPages.kt (LessonPage) | Terminology → guide | Yes | Yes | Rules added; says when the AI assistant sends data |
| `data_storage_explanation` | PrivacyPages.kt (StoragePage) | Help → How local storage works | Yes | Yes | none found |
| `privacy_security_overview` | PrivacyPages.kt (PrivacyPage) | Settings → Privacy & data ownership | Yes | Yes | none found |
| `privacy_preferences` | PrivacyPages.kt (PrivacyPreferencesPage) | Settings → Privacy & data ownership → Privacy preferences | Yes | Yes | Notification amounts are a switch here, not a page |
| `sensitive_content_protection` | PrivacyPages.kt (SensitivePage) | Settings → Privacy & data ownership → Privacy preferences → Sensitive content | Yes | Yes | No claim about copied text: the app does not mark it as sensitive |
| `application_permissions_manager` | PrivacyPages.kt (AccessPage) | Settings → Privacy & data ownership → Permissions manager | Yes | Yes | Also covers permission_status |
| `data_ownership_overview` | PrivacyPages.kt (OwnershipPage) | Settings → Privacy & data ownership → Data ownership | Yes | Yes | none found |
| `privacy_data_ownership` | PrivacyPages.kt (PrivacyDesignPage) | Settings → Privacy & data ownership → Privacy by architecture | Yes | Yes | Lists the optional features that use the internet |
| `financial_opportunities` | OpportunitiesTab.kt | Insights → Opportunities | Yes | Yes | Only observations from own records; no "save per year" claims, investment ideas or tax wording |
| `backup_reminder_settings` | BackupPages.kt (RemindersPage) | Backup & data → Preferences → Backup reminders | Yes | Yes | Off until turned on |
| `restore_conflict_resolution` | RestorePages.kt (ConflictsPage) | Restore → preview → Review changes | No | Yes | Newer version preselected; light theme not captured |
| `restore_progress` | RestorePages.kt (RestoringPage) | During a restore | No | Yes | No percentage; light theme not captured |
| `import_progress` | ImportPages.kt (ImportDonePage) | During an import | No | Yes | No percentage: all rows are added in one step; light theme not captured |

Light images of introduction steps 2 to 4 were taken before a repeated small heading was removed; the dark ones show the final state.

## Not counted as screens

- `first_account_setup`: same step as `add_your_first_account`.
- `permission_status`: same content as the permissions manager.
- `onboarding_privacy_states, insights_edge_empty_states, backup_portability_states`: galleries of states for designers.

## Still to do for the redesign

- Cards: `add_edit_card`, `card_activity_payments`, `card_statements_billing`
- Cards / Insights: `credit_utilization_analysis`
- Import / Export: `export_options`, `export_progress (implemented but not visually verified)`, `select_import_file`
- Insights / Cash Flow: `cash_flow_details`, `cash_flow_history`, `cash_flow_overview`
- Insights / Health: `financial_health_details`, `financial_health_overview`
- Insights / Net Worth: `asset_liability_breakdown`, `asset_liability_details`, `net_worth_history`, `net_worth_overview`
- Insights / Savings: `savings_analytics`
- Insights / Spending: `category_breakdown`, `category_spending_details`, `merchant_analysis`, `spending_overview`, `top_unusual_spending`
- Loans: `add_edit_loan`, `debt_commitments`, `emi_details`, `loan_repayment_analysis`
- Planning / Bills: `add_edit_recurring_payment`, `add_edit_reminder`
- Planning / Budgets: `budget_alerts`, `budget_history`, `create_edit_budget`
- Planning / Calendar: `financial_event_details`
- Planning / Goals: `add_contribution`, `create_edit_goal`
- Planning / IOUs: `money_lent_borrowed`, `person_details`, `record_lending_or_borrowing`, `record_repayment`
- Reconciliation: `salary_credit_matching (implemented but not visually verified)`
- Reports: `report_preview`
- Security: `biometric_setup`
- Security / App Lock: `app_lock_preferences`, `app_lock_screen`, `authentication_recovery`, `automatic_lock_settings`, `confirm_app_pin`, `create_app_pin`, `recovery_information`
- Settings: `notification_privacy_settings`

Release checks are separate, in [SPRINT07_RELEASE_READINESS.md](SPRINT07_RELEASE_READINESS.md).
