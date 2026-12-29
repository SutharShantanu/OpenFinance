# OpenFinance — Sprint 0.1 & Sprint 1 Handoff

**Date:** 2026-12-29  
**Pre-modification assessment:** [SPRINT01_ASSESSMENT.md](SPRINT01_ASSESSMENT.md)

## 1. Features Completed

### Phase A — Sprint 0.1 Integration Completion
- **A1. `.ofbak` Backup UI (`SettingsScreen.kt`, `SettingsViewModel.kt`, `Sprint01Dialogs.kt`):**
  - Added **Export encrypted archive (.ofbak)** via Android SAF (`CreateDocument`) with password + confirmation.
  - Updated **Restore encrypted backup (.ofbak / .pwbackup)** to auto-detect `OFBK` magic bytes, prompt for password, verify header AAD/schema/KDF, display `OfbakRestorePreviewDialog` (entity counts, local conflicts, Merge vs Replace resolution), and run atomic `restoreFromOfbakArchive`.
  - Preserved legacy `.pwbackup` export and import options untouched.
- **A2. SMS Consent Onboarding (`SettingsScreen.kt`, `Sprint01Dialogs.kt`, `SettingsViewModel.kt`):**
  - Added `SmsConsentDialog` explaining on-device processing, financial-sender scope, OTP/promo exclusion, review-first approval, and manual-entry fallback.
  - Wired to `UserPreferences.smsConsentGranted` and the existing `READ_SMS` / `RECEIVE_SMS` permission launcher.
  - Corrected misleading copy on the Permissions row (`Manual entry works without SMS`).
- **A3. EPF/EPS Planning Inputs (`PlanningDialogs.kt`):**
  - Added separate validated inputs in `SalaryEditorSheet` for **Employee EPF / mo** (`employeeEpfPaise`), **Employer EPF / mo** (`employerEpfPaise`), and **EPS (Pension) / mo** (`epsPaise`).
  - Persists all three independently while keeping legacy `pfContributionPaise` aligned with `employeeEpfPaise` for backward compatibility.
- **A4. Offline Typography (`app/src/main/res/font/`, `Type.kt`):**
  - Bundled official SIL OFL variable fonts: `albert_sans.ttf` (126 KB), `commissioner.ttf` (712 KB), and `source_code_pro.ttf` (208 KB).
  - Configured `AlbertSansFamily` (display/headlines), `CommissionerFamily` (body/UI/labels), and `SourceCodeProFamily` (monetary telemetry/refs/tabular numerals `tnum`) while preserving legacy font choices (`Google Sans Flex`, `JetBrains Mono`).

### Phase B — Sprint 1 Production Transaction Engine
- **B1. Transaction Creation (`TransactionEditorDialog.kt`):**
  - Fixed `initialType` bug (previously hardcoded `TransactionType.EXPENSE` for new entries).
  - Dynamic primary button label (`"Save ${selectedType.label}"`).
  - Pre-save `LedgerValidator.validateTransaction` error display inside the sheet.
- **B2. Transaction Editing, Deletion & Duplication (`ActivityViewModel.kt`, `ActivityScreen.kt`):**
  - Added `duplicateTransaction(tx)` producing a fresh UUID copy with cleared `paymentTarget`, `paymentInstallment`, and `linkedTransactionId` links so loan/card reconciliation stays accurate.
  - Added one-tap **Duplicate** action in the Transaction Inspect sheet alongside **Edit**, **Delete**, and **Track IOU**.
  - Added user confirmation toast when deleting a transaction.
- **B3. Activity Filtering (`ActivityViewModel.kt`, `ActivityScreen.kt`):**
  - Added `sourceFilter: TransactionSource? = null` to `ActivityFilterState`, filter logic, `Clear all` reset, and horizontal **Source** filter chip row (`All sources`, `Manual`, `Notification`, `CSV Import`, `SMS Paste`, `SMS Inbox`).
- **B4. SMS-to-Ledger Pipeline Integration (`FinanceRepository.kt`):**
  - Routed `SMS_INBOX` and `SMS_PASTE` through `SmsParserPipeline` inside `ingestRawTextDetection`.
  - Rejects OTPs, promos, and oversized/malformed messages; computes SHA-256 fingerprints; omits raw SMS bodies from `DetectionRecordEntity.notes`; never auto-posts ambiguous transactions.
- **B5. Regression & Integration Tests (`TransactionEngineSprint1Test.kt`):**
  - Added 6 tests covering edit/delete balance recalculation, SMS pipeline OTP/promo rejection & redaction, Room v7 EPF/EPS persistence, `.ofbak` wrong-password/preview/replace/merge, `sourceFilter` + sorting state, and bundled offline font assets.

## 2. Existing Features Preserved
All 5 primary destinations (`Home`, `Activity`, `Insights`, `Planning`, `Settings`), `.pwbackup` export/import, Google Drive encrypted backup, Gmail statements, Drive payslips, BYOK AI chat, MCP/Splitup, Glance widgets, App Lock + Decoy PIN + Biometrics, and legacy `FontChoices` remain fully intact.

## 3. Database Changes & Migrations
- No additional schema bump required beyond Sprint 0's **Room v7** (`employeeEpfPaise`, `employerEpfPaise`, `epsPaise` columns on `salary_records`, migrated safely from v1–v6 via `MIGRATION_6_7`).

## 4. Test & Build Results
- **Unit & Robolectric suite (`:app:testDebugUnitTest`):** `TOTAL=208 FAILURES=0 ERRORS=0 SKIPPED=0` (all 202 baseline tests + 6 new Sprint 0.1/1 tests).
- **Build (`:app:assembleDebug`):** `BUILD SUCCESSFUL in 50s` (`app/build/outputs/apk/debug/app-debug.apk`).
- **Device testing:** Sprint 0 APK was installed and live-verified on `Nothing A009P` (`00365767F005601`, Android 17.0) with confirmed SQLCipher encryption at rest and clean `logcat`. For the updated Sprint 0.1/1 APK install step, `adb` reported `device '00365767F005601' not found` (phone disconnected). No emulator was launched due to host memory pressure (`earlyoom`, ~3 GiB free RAM, 0 swap). Re-run `adb install -r app/build/outputs/apk/debug/app-debug.apk` once the phone is reconnected.

## 5. Known Limitations & Remaining Risks
- **Google Play `READ_SMS` policy:** Play approval for `READ_SMS`/`RECEIVE_SMS`/`SEND_SMS` is not guaranteed; verify current policy and consider a Play flavor without SMS permissions while keeping manual entry + CSV/PDF import first-class.
- **Host memory note:** Machine runs `earlyoom` with ~3 GiB free RAM and no swap; Gradle runs reliably with `-Xmx1024m -XX:ReservedCodeCacheSize=160m` for compilation and `-Xmx512m` for unit tests.
- **Hardware Keystore testing:** Unit tests run under Robolectric (verifying fail-closed behavior); full Keystore + `.ofbak` SAF UI walkthrough should also be exercised on physical devices before production release.
- **Untracked reference archive:** `stitch_openfinance_android_redesign.zip` remains untracked in the repo root.
