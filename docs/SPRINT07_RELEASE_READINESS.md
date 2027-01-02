# OpenFinance — Sprint 7 Release-Readiness Scorecard (Sprint 7A & 7B)

**Date:** 2026-12-30  
**Branch:** `stitch_revamp`  
**Recommended Target:** **Internal Testing / GitHub Pre-Release APK** (NOT public Google Play submission yet)


## Status on 2027-01-02: BLOCKED

Current candidate: `1.0.53-rc14`, checked on the [emulator](RC14_REPORT.md); RC13 is [the one before](RC13_EMULATOR_REPORT.md). Checks below that it does not repeat are from `1.0.53-rc11` and its Google Play build. Decision and evidence: [SPRINT12_4_RELEASE_DECISION.md](SPRINT12_4_RELEASE_DECISION.md). It replaces older results below where they differ.

| Gate | Status |
|---|---|
| Update from the released v1.0.52, every field compared | PASS |
| Lock, decoy session, database encryption, unreadable database | PASS |
| Backup, merge, replace, wipe and restore, damaged files, full storage, forced stop | PASS |
| 405 tests, lint without errors | PASS on RC14 |
| Power cut seconds after a restore | FAIL, [known problem](RC14_REPORT.md) |
| Sync never removes what the user entered | PASS, fixed |
| Entries removed earlier can be found and restored by choice | PASS. Rarely provable, and the app says so |
| Application ID | Confirmed by the owner as final |
| Move from the direct app to the Play build by backup | PASS |
| Google Play build without SMS access and in-app updates | PASS |
| Signing rotation rehearsal with throwaway keys | PASS, [matrix](SIGNING_ROTATION_REHEARSAL.md) |
| Payslip storage for v1.0 | Accepted by the owner, disclosed in the app and the release notes |
| TalkBack, keyboard, 175% text | PASS for the pages listed, NOT TESTED for the rest |
| Second physical phone | NOT TESTED, none available |
| Backup of the existing signing key | Open, done by the owner |
| Production signing key | BLOCKED. [Strategy](SIGNING_AND_MIGRATION_PLAN.md) conditionally approved, key not yet |
| Play store entry | BLOCKED, [draft](PLAY_STORE_DRAFT.md) ready |
| Google Drive and Gmail against imitated answers | PASS on RC13's code, [results](RC12_GOOGLE_LOCAL_TESTS.md) |
| Google Drive and Gmail with a real account | DEFERRED, needs a dedicated test account |
| Google verification for restricted permissions | BLOCKED, [requirements](GOOGLE_OAUTH_VERIFICATION.md) |
| Android developer verification | BLOCKED, [checklist](DEVELOPER_VERIFICATION_CHECKLIST.md) ready, to be registered by the owner |

**Do not merge into `master` before the release is accepted:** it publishes a release automatically.

## 1. Release-Gate Summary

| Gate | Status | Evidence / Notes |
|---|---|---|
| **Sprint 5 Financial Intelligence verified** | **PASS** | `FinancialIntelligenceEngine.kt`, `Sprint5FinancialIntelligenceTest.kt` (`5/5`), wired into `InsightsViewModel.kt` & `InsightsScreen.kt`, documented in `FINANCIAL_INTELLIGENCE_SPEC.md` & `SPRINT05_HANDOFF.md` |
| **Database encryption (SQLCipher + Keystore)** | **PASS** | Live DB `openfinance_finance.db` is `0600` (`-rw-------`), encrypted header `1e 02 60 56 bf 90 d8 6d ...` (no plaintext SQLite header). Zero hardcoded DB keys. |
| **Existing-user upgrade (Room migrations)** | **PASS** | Automated `DatabaseMigrationTest` (v1→v9, `2/2` pass) + live on-device SQLCipher upgrades v6→v7→v8→v9 on `Nothing A009P` preserving all real accounts/balances/transactions |
| **Android Auto Backup / Transfer disabled** | **PASS** | `allowBackup="false"`, `backup_rules.xml`, `data_extraction_rules.xml` exclude all domains (cloud-backup & device-transfer) |
| **Sensitive logging / SQL injection audit** | **PASS** | Static scan: `0` sensitive `Log.*` calls (SMS/PIN/password/token/PDF body), `0` interpolated `execSQL`/`rawQuery` |
| **Financial & security regression tests** | **PASS** | `225/225` unit tests across `55` suites passing (`0` failures, `0` errors, `0` skipped) covering ledger invariants, accounts/cards/loans, planning, salary/income/EPF-EPS, intelligence, SMS pipeline, PIN lockout, `.ofbak` crypto, and migrations |
| **UI parity & accessibility baseline** | **PASS** | 204/204 Stitch screens audited; `0` `<48dp` button hits, `0` `<12sp` labels, `0` hardcoded colors outside `ui/theme/`, `0` `LazyColumn` `items` without `key`, live dark-mode walkthrough verified on `Nothing A009P` |
| **Cold start & memory profile (debug APK)** | **PASS** | `TotalTime: 2357 ms`, `TOTAL PSS: 210.7 MB` (`Native 15.2 MB`, `Dalvik 16.0 MB`, `Graphics 43.6 MB`), `0` OpenFinance `logcat` errors |
| **R8 / ProGuard keep rules** | **PASS (fixed)** | Added missing `net.zetetic.**` (SQLCipher JNI) and `OfbakHeader`/`SalaryComponent*` keep rules in `app/proguard-rules.pro`. `:app:compileReleaseKotlin` passed. |
| **Minified Release APK (`:app:assembleRelease`)** | **PENDING** | Running in `task-1107` (updated below on completion) |
| **Production release keystore signing** | **BLOCKED** | `my-upload-key.jks` absent locally (`app/build.gradle.kts` falls back to `debugConfig`). Must provision dedicated upload keystore (outside Git) before public distribution. |
| **Google Play restricted permissions policy** | **BLOCKED (Play Store)** | `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, and `REQUEST_INSTALL_PACKAGES` require Play declaration/flavor split (strip SMS/self-updater in a Play flavor; keep for GitHub sideload APK). |
| **Cross-device `.ofbak` restore drill** | **NOT TESTED** | Automated round-trip, wrong-password, tamper, unsupported-schema, and merge/replace tests pass in JVM/Robolectric (`OfbakAndSecurityTest` `12/12`, `Sprint4SalaryIncomeEngineTest`). **Physical 2-device export→restore drill not yet executed.** |
| **TalkBack / Dynamic Font Scaling / 24h Battery** | **NOT TESTED** | Requires manual hardware QA before public release. |
| **SAF password-protected PDF live unlock** | **NOT TESTED** | Code implemented in `PayslipReviewDialog`; not interactively tested with a real encrypted PDF on device. |

## 2. Three Mandatory Pre-Release Actions Before Public Launch
1. **Cross-device backup restoration drill:** Export an `.ofbak` archive on device A, transfer externally, install clean on device B (or second profile), verify decryption, preview conflict counts, restore, and cross-check every account balance, loan, card, salary record, EPF/EPS bucket, and planning entry.
2. **Release keystore & R8 runtime smoke test:** Sign with a dedicated upload keystore (never `debugConfig`), install the R8-minified APK over the current debug-free install (upgrade path without wiping data), and verify SQLCipher open, `.ofbak` serialize/deserialize, PDFBox, and Gmail/Drive flows under ProGuard/R8.
3. **Google Play flavor split (if publishing on Play):** Remove `REQUEST_INSTALL_PACKAGES`, and evaluate/strip `READ_SMS`/`RECEIVE_SMS`/`SEND_SMS` unless explicit Play policy approval is obtained (manual entry + CSV/PDF import remain 100% functional without SMS permission).

## 3. Known Remaining Low-Risk Items
- **Backup preflight disk-space check:** Add `StatFs` available-space warning before large `.ofbak` exports.
- **Local MCP server HTTP warning:** `LocalMcpServer` uses `http://` on local LAN (opt-in with bearer token); document local-network-only usage clearly in-app.
- **Untracked reference file:** `stitch_openfinance_android_redesign.zip` remains uncommitted in repo root.
