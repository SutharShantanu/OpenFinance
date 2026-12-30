# Emulator Evidence Manifest — Stitch UI Implementation Audit

**Capture date:** 2026-12-30  
**Device:** `emulator-5554` (`sdk_gphone64_x86_64`), Android 16 / API 36, 1080×2400 @ 420 dpi  
**Method:** Real emulator captures driven through the installed app with `agent-device`; **not** Compose previews, screenshots from source, or mockups. Every PNG is 1080×2400.

## Build under test

| Item | Value |
|---|---|
| Package | `com.aistudio.openfinance.k7m9xp` |
| Version | `1.0.53-rc` (versionCode `2053`; minSdk 24, targetSdk 36) |
| Installed APK `lastUpdateTime` | `2026-12-30 15:29:03` |
| Local APK | `app/build/outputs/apk/release/app-release.apk` |
| APK size / build time | `22,050,125` bytes, `2026-12-30 15:17:13 +0530` |
| APK SHA-256 | `271ff20b8fa99e868e4b61af7d7c2f40af53b31f2051403b3a3cd31a8ae1df3f` |
| Source branch / HEAD | `stitch_revamp` / `6791c6a` plus uncommitted Sprint 4–7 work |
| Stitch reference archive | `stitch_openfinance_android_redesign`: 204 screen directories (204 `code.html`, 203 `screen.png`; `backup_portability_states_openfinance` has HTML only) |

## How captures were taken

```bash
AD=agent-device
$AD press 'text="Activity"' --settle
$AD snapshot -i
$AD screenshot /tmp/opencode/audit_capture.png
```

- Top-level navigation used the five bottom-nav destinations (Home, Activity, Insights, Planning, Settings), then in-screen tabs and Settings sections.
- Scroll states were captured with `agent-device scroll down --settle`.
- The onboarding dialog was opened from **Settings → About → Getting started guide**.
- `adb` was used only for package/build/device metadata, never to drive or fake the UI.
- Final evidence files are stored under `docs/stitch_audit/`; no app source, resources, or database code was changed by the audit.

## Screenshot manifest (42 files)

All files are in [`docs/stitch_audit/screenshots/`](screenshots/).

| # | File | Surface / state captured | Route path | Audit use |
|---:|---|---|---|---|
| 1 | `home.png` | Home dashboard top | `Home` | Core 5 comparison; header, hero card, FAB/AI overlap |
| 2 | `home_scrolled.png` | Home dashboard scrolled | `Home` | Content/cards below fold |
| 3 | `activity.png` | Activity → Transactions | `Activity → Transactions` | Core 5 comparison; FAB overlap on rows |
| 4 | `activity_Review__4_.png` | Activity → Review queue | `Activity → Review` | Unreviewed/uncategorized rows in legacy UI |
| 5 | `activity_Categories.png` | Activity → Categories | `Activity → Categories` | Legacy category view |
| 6 | `activity_IOUs__2_.png` | Activity → IOUs | `Activity → IOUs` | IOU list in legacy UI |
| 7 | `activity_add_transaction.png` | Transaction editor sheet | `Activity → +` | Dialog/sheet architecture check |
| 8 | `insights.png` | Insights → Overview | `Insights → Overview` | Core 5 comparison |
| 9 | `insights_Categories.png` | Insights → Categories | `Insights → Categories` | Legacy breakdown layout |
| 10 | `insights_Net_Worth.png` | Insights → Net Worth | `Insights → Net Worth` | Legacy net-worth layout |
| 11 | `insights_Tax.png` | Insights → Tax | `Insights → Tax` | Additional tab not in Stitch core set |
| 12 | `insights_Career.png` | Insights → Career | `Insights → Career` | Additional tab |
| 13 | `insights_Health.png` | Insights → Health | `Insights → Health` | Legacy health score tab |
| 14 | `planning.png` | Planning → Budgets default | `Planning → Budgets` | Core 5 comparison; “New Budget” FAB covers Create button |
| 15 | `planning_Cards.png` | Planning → Cards | `Planning → Cards` | Card outstanding/limit layout |
| 16 | `planning_Loans.png` | Planning → Loans | `Planning → Loans` | Loan row/EMI layout |
| 17 | `planning_Goals.png` | Planning → Goals | `Planning → Goals` | Goal progress layout |
| 18 | `planning_Bills.png` | Planning → Bills | `Planning → Bills` | Recurring payment layout |
| 19 | `planning_Calendar.png` | Planning → Calendar | `Planning → Calendar` | Calendar/events layout |
| 20 | `settings.png` | Settings root top | `Settings` | Core 5 comparison; AI FAB covers MCP row |
| 21 | `settings_scrolled.png` | Settings root scrolled | `Settings` | Lower settings sections |
| 22 | `settings_accounts.png` | Settings → Accounts & Cards | `Settings → Accounts & Cards` | Accounts section |
| 23 | `settings_accounts_cards.png` | Settings → Accounts & Cards (cards) | `Settings → Accounts & Cards` | Credit-card management section |
| 24 | `settings_salary.png` | Settings → Salary & Income root | `Settings → Salary & Income` | Legacy salary hub |
| 25 | `settings_salary_Salary.png` | Salary & Income → Salary | `Settings → Salary & Income → Salary` | Salary tab |
| 26 | `settings_salary_Income.png` | Salary & Income → Income | `Settings → Salary & Income → Income` | Income tab |
| 27 | `settings_salary_Payslips.png` | Salary & Income → Payslips | `Settings → Salary & Income → Payslips` | Payslips tab |
| 28 | `settings_salary_Reconcile.png` | Salary & Income → Reconcile | `Settings → Salary & Income → Reconcile` | Reconciliation tab |
| 29 | `settings_salary_EPF_EPS.png` | Salary & Income → EPF/EPS | `Settings → Salary & Income → EPF/EPS` | EPF/EPS tab |
| 30 | `settings_salary_Annual.png` | Salary & Income → Annual | `Settings → Salary & Income → Annual` | Annual summary tab |
| 31 | `settings_insurance.png` | Settings → Insurance Vault | `Settings → Insurance Vault` | Policy vault |
| 32 | `settings_gmail.png` | Settings → Gmail Statements | `Settings → Gmail Statements` | Gmail connection |
| 33 | `settings_appearance.png` | Settings → Appearance & Motion | `Settings → Appearance & Motion` | Theme/motion controls |
| 34 | `settings_ai.png` | Settings → AI Assistant | `Settings → AI Assistant` | BYO-key settings |
| 35 | `settings_mcp.png` | Settings → Connected apps (MCP) | `Settings → Connected apps (MCP)` | MCP settings |
| 36 | `settings_import_export.png` | Settings → Import & Export | `Settings → Import & Export` | Confirms only three legacy actions |
| 37 | `settings_security.png` | Settings → Security & Backups | `Settings → Security & Backups` | Backup/restore hub |
| 38 | `settings_reminders.png` | Settings → Reminders | `Settings → Reminders` | Notification/reminder toggles |
| 39 | `settings_sync.png` | Settings → Automatic sync | `Settings → Automatic sync` | Daily task schedule/last-run results |
| 40 | `settings_permissions.png` | Settings → Permissions | `Settings → Permissions` | Permission manager |
| 41 | `settings_about.png` | Settings → About | `Settings → About` | About/privacy copy; entry to onboarding guide |
| 42 | `onboarding_intro_dialog.png` | 4-step onboarding `AlertDialog` | `Settings → About → Getting started guide` | Replaces Stitch multi-screen onboarding |

## Comparison boards (7 files)

All files are in [`docs/stitch_audit/comparisons/`](comparisons/).

| File | Contents |
|---|---|
| `core_5_routes_stitch_vs_emulator.png` | Stitch vs emulator for Home, Activity, Insights, Planning, Settings |
| `subscreens_1_stitch_vs_emulator.png` | Stitch vs emulator for Salary, Cards, Loans, Goals |
| `subscreens_2_stitch_vs_emulator.png` | Stitch vs emulator for Bills, Calendar, Transactions, EPF/EPS, Annual |
| `onboarding_stitch_vs_emulator.png` | Stitch welcome/introduction/privacy vs actual 4-step dialog |
| `emulator_screens_1.png` | Contact sheet of emulator screenshots 1–20 |
| `emulator_screens_2.png` | Contact sheet of emulator screenshots 21–40 |
| `emulator_screens_3.png` | Contact sheet of emulator screenshots 41–42 |

## Observed UI facts used in the audit

- All five primary destinations use legacy Material 3 Expressive structure (`TopAppBar`, tonal cards, pill tabs, `ShortNavigationBar`) rather than Stitch flat editorial layouts.
- Floating AI button persists across main screens; it occludes content in Activity, Planning, and Settings. Activity and Planning render a second FAB (`+` / `New Budget`) that overlaps rows/buttons.
- All Settings content is held inside the single `Settings` route via `remember` state; there are no dedicated routes for Stitch onboarding, import/export steps, backup management, account/card/budget detail, reports preview, or data/reset tools.
- The 4-step onboarding modal is the only onboarding surface; it is reached from Settings → About rather than the full Stitch first-run sequence.
- `StateComponents.kt` has zero call sites outside itself; state screens remain ad hoc legacy components.
- No reset-application/wipe-all-data or clear-cache UI was found in the installed app or `SettingsScreen.kt`.
