# OpenFinance — Sprint 0.1 & Sprint 1 Pre-Modification Assessment

**Date:** 2026-12-29  
**Baseline:** Sprint 0 complete — 202/202 unit tests passing, debug APK installed and live-verified on Nothing A009P (Android 17.0).

## 1. Existing Screen, Route & Feature Inventory (Zero Regressions Allowed)

### Primary Routes (`OpenFinanceRoute`)
1. `Home` — total cash, debt coverage, net worth, monthly income/spent/net, safe-to-spend, quick actions (`+ Expense`, `Categorize`), accounts carousel, alerts, SMS sync button.
2. `Activity` — pill tabs (`Transactions`, `Review`, `Categories`, `IOUs`), search bar, filters, date range, sorting, FAB quick actions (manual entry, paste SMS), transaction editor sheet, split transactions, encrypted receipts, tags, warranty, payee rule learning.
3. `Insights` — pill tabs (`Overview`, `Categories`, `Net Worth`, `Tax`, `Career`), health score, interactive charts, EPF/career view, global floating BYOK AI chat sheet.
4. `Planning` — pill tabs (`Budgets`, `Cards`, `Loans`, `Goals`, `Bills`, `Calendar`), credit card statement details & due badges, loan EMI schedules & prepayment simulator, salary records, recurring bills, savings goals.
5. `Settings` — Google sign-in, Accounts & Cards, Salary & Income, Insurance Vault, Gmail Statements, Appearance & Motion (theme, dynamic color, palette, font, balance privacy masking), AI Assistant (BYOK), Connected apps (MCP/Splitup), Import & Export (CSV/JSON), Security & Backups (4-digit PIN, decoy PIN, biometrics, screenshot blocking, Google Drive backup, `.pwbackup`), Permissions, Reminders, About/Updates.

### Existing Database Entities (Room v7, SQLCipher)
`accounts`, `categories`, `transactions`, `transaction_splits`, `credit_cards`, `loans`, `salary_records` (with `employeeEpfPaise`, `employerEpfPaise`, `epsPaise`), `budgets`, `savings_goals`, `goal_contributions`, `recurring_payments`, `detection_records`, `investments`, `person_debts`, `sync_outbox`.

## 2. Specific Integration Gaps & Bugs Found

| ID | Phase | File | Finding | Fix Plan |
|---|---|---|---|---|
| GAP-1 | A1 | `SettingsScreen.kt`, `SettingsViewModel.kt` | `.ofbak` engine & repository APIs exist (`OfbakArchiveManager`, `exportOfbakArchive`, `previewOfbakRestore`, `restoreFromOfbakArchive`) but Settings UI only exposes `.pwbackup`. | Add `.ofbak` export/restore SAF launchers, confirmation dialog, and Restore Preview dialog with Merge/Replace conflict resolution and typed error feedback. Preserve `.pwbackup` untouched. |
| GAP-2 | A2 | `SettingsScreen.kt` (Permissions), `SettingsViewModel.kt` | Permissions screen launches `READ_SMS`/`RECEIVE_SMS` directly without recording explicit `smsConsentGranted` or showing a dedicated SMS consent explanation sheet. | Add `SmsConsentDialog` explaining purpose, on-device processing, OTP/promo exclusion, user-approval requirement, and manual-entry fallback; wire to `setSmsConsentGranted(...)` and existing permission launcher. |
| GAP-3 | A3 | `PlanningDialogs.kt` | `SalaryEditorSheet` only edits legacy single `pfContributionPaise`, not separate `employeeEpfPaise`, `employerEpfPaise`, and `epsPaise`. | Add three distinct validated fields in `SalaryEditorSheet`, persisting all three separately while keeping `pfContributionPaise` synced to `employeeEpfPaise` for backward compatibility. |
| GAP-4 | A4 | `app/src/main/res/font/`, `Type.kt` | Stitch fonts (`Albert Sans`, `Commissioner`, `Source Code Pro`) are not bundled in `res/font/`. | Fetch official OFL fonts (if available) into `res/font/` and wire them in `Type.kt` with `tnum` and `>= 12sp` floor while retaining existing `FontChoices`. |
| GAP-5 | B1 | `TransactionEditorDialog.kt` | `TransactionEditorSheet` accepts `initialType` parameter but hardcodes `TransactionType.EXPENSE` when creating a new transaction (line 117), and button text hardcodes `"Save Expense"` (line 922). | Honor `initialType`, allow selecting transaction type cleanly (Expense, Income, Transfer, Refund, etc.), update CTA label dynamically (`"Save ${selectedType.label}"`), and surface `LedgerValidator` errors before saving. |
| GAP-6 | B2 | `ActivityViewModel.kt`, `ActivityScreen.kt` | No one-tap **Duplicate Transaction** helper in `ActivityViewModel` / transaction action sheet. | Add `duplicateTransaction(tx)` creating a fresh confirmed/pending copy with new ID/timestamp while preserving relationships safely and validating via `LedgerValidator`. |
| GAP-7 | B3 | `ActivityViewModel.kt`, `ActivityScreen.kt` | `ActivityFilterState` supports search, type, account, category, tag, amount range, date range, and sort — missing **TransactionSource filter**. | Add `sourceFilter: TransactionSource? = null` to `ActivityFilterState`, filter logic, and chip row in the Activity filter UI. |
| GAP-8 | B4 | `FinanceRepository.kt` | `ingestRawTextDetection` uses legacy `TransactionParserEngine` directly instead of delegating through the isolated `SmsParserPipeline` adapters/fingerprinting/OTP/promo guard. | Integrate `SmsParserPipeline` into `ingestRawTextDetection` so every raw SMS goes through sanitization → adapter → OTP/promo rejection → confidence → duplicate check → review queue (never storing raw SMS body or auto-posting ambiguous records). |

## 3. Verification Strategy

1. Complete Phase A (A1 → A4), keeping every existing `.pwbackup`, `FontChoices`, and Settings feature intact.
2. Complete Phase B (B1 → B5) with focused tests for every new workflow and invariant.
3. Run full unit tests (`:app:testDebugUnitTest`) targeting **202+ passing tests**.
4. Build `:app:assembleDebug` and verify live on attached `Nothing A009P` (Android 17.0) with Logcat + SQLCipher checks.
5. Update all engineering docs and write `SPRINT01_HANDOFF.md`.
