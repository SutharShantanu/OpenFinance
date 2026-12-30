# OpenFinance — Sprint 6 Handoff (UI Parity, UX Completion & Accessibility Remediation)

**Date:** 2026-12-30  
**Branch:** `stitch_revamp` (local changes ready; not yet committed/pushed)  
**Source audit:** [STITCH_UI_AUDIT_REPORT.md](STITCH_UI_AUDIT_REPORT.md) & [STITCH_UI_AUDIT_204_MATRIX.md](STITCH_UI_AUDIT_204_MATRIX.md)

## 1. P1 Audit Fixes Completed & Live-Verified
1. **Accessibility touch targets (`48dp` minimum):** Upgraded the 3 `26.dp` `IconButton`s in [AiChatSheet.kt](../app/src/main/java/com/example/ui/screens/insights/AiChatSheet.kt) lines `1080`, `1083`, `1202` to `48.dp` (`16.dp` glyph). Re-audit scan reports **0 `<48dp` button hits** across `app/src/main/java/com/example/ui/`.
2. **Stitch default brand palette:** Flipped `dynamicColorEnabled` default from `true` to `false` in [UserPreferencesRepository.kt](../app/src/main/java/com/example/data/preferences/UserPreferencesRepository.kt) (`System · Emerald Teal` verified live on `Nothing A009P`, preserving the user Material You toggle in `Settings → Appearance & Motion`).
3. **Floating AI FAB overlap eliminated:** Hid `FloatingAiButton` in [MainActivity.kt](../app/src/main/java/com/example/MainActivity.kt) while on `Planning → Calendar` (`!planningHasFab`) and inside `Settings → Salary & Income` (`settingsInSalary`). Verified live on `Nothing A009P` — zero overlap on `Calendar` (`₹13,398`) and `Salary & Income` (`Reconcile` / `Annual`).

## 2. Selective UX Completion (Zero Route Sprawl)
- **First-run onboarding guide ([OnboardingIntroDialog.kt](../app/src/main/java/com/example/ui/OnboardingIntroDialog.kt)):** 4-step modal guide (Local-First Privacy → Optional SMS / Manual → 4-Digit PIN & `.ofbak` → Ready) persisted via `onboardingCompleted` DataStore flag. Re-openable anytime from `Settings → About → Getting started guide`.
- **Cold-start race condition caught live & fixed:** Initial APK flashed `OnboardingIntroDialog` on an existing install before Room/DataStore emitted real rows. Added `InsightsUiState.hasLoadedData` guard in [InsightsViewModel.kt](../app/src/main/java/com/example/ui/screens/insights/InsightsViewModel.kt) and [MainActivity.kt](../app/src/main/java/com/example/MainActivity.kt); re-verified zero flash on cold relaunch on `Nothing A009P`.
- **Wired unit-tested Sprint 3 Planning actions in [PlanningScreen.kt](../app/src/main/java/com/example/ui/screens/planning/PlanningScreen.kt):**
  - Budgets row menu → **`Duplicate to next month`** (`viewModel.duplicateBudget`)
  - Goals row menu → **`Withdraw`** dialog with over-withdrawal guard (`viewModel.withdrawGoalContribution`)
  - Recurring Bills row menu → **`Record payment now`** (`viewModel.executeRecurringPayment`, idempotent)

## 3. Verified `backup_portability_states_openfinance` (16 Stitch HTML States)

The Stitch archive contains HTML only (no PNG) for `backup_portability_states_openfinance`, listing 16 system states. Audit against `OfbakArchiveManager.kt`, `FinanceRepository.kt`, `Sprint01Dialogs.kt`, and `SettingsScreen.kt`:

| # | Stitch State | Android Status | Evidence |
|---:|---|---|---|
| 1 | No backup created yet | Covered | Empty hint & export CTAs in `Settings → Security & Backups` |
| 2 | Creating encrypted backup… | Covered | Off-main-thread export status message |
| 3 | Backup saved and verified | Covered | Snackbar confirmation after SAF write |
| 4 | Backup could not be written | Covered | `runCatching` failure message |
| 5 | Backup paused before completion | Partial | Atomic transaction rollback on error; no explicit pause/resume |
| 6 | Not enough free device space | Partial | Fails safely via I/O error; no preflight `StatFs` check yet (Sprint 7 candidate) |
| 7 | Unsupported archive format | Covered | `OfbakException.UnsupportedFormat` / `UnsupportedKdf` |
| 8 | Backup file failed checksum check | Covered | GCM tag + header AAD (`AEADBadTagException`) |
| 9 | Backup created by a newer version | Covered | `OfbakException.UnsupportedSchema` |
| 10 | Incorrect archive password | Covered | Inline error in unlock dialog (`WrongPasswordOrTampered`) |
| 11 | 14 matching transactions found | Covered | `conflictingTransactionCount` / `conflictingAccountCount` in `OfbakRestorePreviewDialog` |
| 12 | 6 rows contain invalid INR amounts or dates | Covered | Validation in `CsvStatementEngine` / `LedgerValidator` |
| 13 | Existing local records differ from backup | Covered | Merge vs Replace choice in `OfbakRestorePreviewDialog` |
| 14 | 1,482 records restored cleanly | Covered | `BackupRestoreSummary` count snackbar |
| 15 | Unencrypted CSV export saved | Covered | Explicit CSV export separate from encrypted `.ofbak`/`.pwbackup` |
| 16 | Backup folder permission revoked | Partial | SAF one-shot picker avoids persistent folder perms; write failure handled cleanly |

## 4. Verification Results
- **Compilation (`:app:compileDebugKotlin`):** `BUILD SUCCESSFUL in 2m 17s` (zero errors, zero new warnings).
- **Unit tests (`:app:testDebugUnitTest`):** **`225` tests across `55` suites — `0` failures, `0` errors, `0` skipped** (`BUILD SUCCESSFUL in 51s`).
  - *Note:* Rebuilt final APK (`task-1068`) changed only `hasLoadedData: Boolean = false -> true` guard; no domain/logic changes followed `task-1035`'s 225/225 pass.
- **Static A11y scan:** `0` `<48dp` button targets, `0` `<12sp` labels, `0` hardcoded `Color(0x...)` outside `ui/theme/`, `0` `LazyColumn` `items` without `key`.
- **Debug APK (`:app:assembleDebug`):** `BUILD SUCCESSFUL in 14s` → `app/build/outputs/apk/debug/app-debug.apk` (`46M`).
- **Live-device dark-mode walkthrough (`Nothing A009P`, Android 17.0):**
  - **Theme default:** `System · Emerald Teal` (Stitch `#121413` charcoal + `#7CD4A7` emerald).
  - **`Home` (dark):** s6_home_dark.png (local capture, not in repo) — verified zero cold-start onboarding flash!
  - **`Planning → Calendar` (dark):** s6_calendar_dark.png (local capture, not in repo) — zero AI FAB overlap!
  - **`Settings → Salary & Income → Reconcile` (dark):** s6_reconcile_dark.png (local capture, not in repo) — full non-truncated discrepancy reason, zero AI FAB overlap!
  - **`Insights → Net Worth` (dark):** s6_insights_dark.png (local capture, not in repo) — crisp forest container, tabular INR, honest EPFO empty state!
  - **`logcat`:** Zero `AndroidRuntime:E`, `FATAL:*`, `SQLiteLog:E`, or `Room:*` errors. Appearance restored to `light`.

## 5. Ready for Sprint 7 — Production Hardening & Release Readiness
- Security & privacy audit (`FLAG_SECURE`, Keystore failover, `READ_SMS` Play policy eligibility + fallback).
- Disaster-recovery drill (export/tamper/wrong-password/merge/replace `.ofbak` on hardware + preflight disk space check).
- Full regression, TalkBack/dynamic font-scaling pass, release signing / ProGuard / R8 verification, and release-candidate validation.
