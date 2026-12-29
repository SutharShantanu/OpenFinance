# OpenFinance — Sprint 0 Handoff

## Completed in Sprint 0

1. **Repository Assessment & Checklist:** Documented in [SPRINT0_ASSESSMENT.md](SPRINT0_ASSESSMENT.md).
2. **Design System Integration:**
   - Updated light/dark default palettes (`EmeraldLightColorScheme`, `EmeraldDarkColorScheme`) and `FinancialColors` in `Color.kt` / `Theme.kt` to match the Stitch redesign (`#FAF9F5`, `#0F3D2E`, `#EAECE4`, `#C9E86B`; dark `#121413`, layered graphite, `#7CD4A7`).
   - Raised all typography minimums to `>= 12sp` in `Type.kt` while keeping tabular numerals (`tnum`).
   - Restored working `hideBalances` privacy masking preference in `UserPreferencesRepository.kt`.
   - Added reusable `StateComponents.kt` (`OpenFinanceLoadingState`, `OpenFinanceEmptyState`, `OpenFinanceErrorState`, `OpenFinanceOfflineState`, `OpenFinancePermissionDeniedState`) with `>= 48dp` targets and accessibility semantics.
3. **Financial Domain & Ledger Engine:**
   - Added pure-domain `LedgerValidator` enforcing transfer/CC-repayment/EMI-principal/salary/EPF/goal/recurring invariants.
   - Wired `LedgerValidator` into `FinanceRepository.saveTransaction`, `saveSalaryRecord`, and `addGoalContribution`.
   - Separated statutory EPF/EPS columns (`employeeEpfPaise`, `employerEpfPaise`, `epsPaise`) on `SalaryRecordEntity` with Room migration **6 → 7** (`app/schemas/.../7.json`).
4. **Encrypted Persistence & Database Health:**
   - Preserved SQLCipher + Android Keystore key wrapping (`DatabaseKeyManager`) and crash-recoverable plaintext migration (`DatabaseEncryptionMigrator`).
   - Added `DatabaseIntegrityChecker` (`PRAGMA integrity_check` + required table verification).
5. **Four-Digit App Lock Hardening:**
   - Fixed `decoyContainer` `rememberSaveable` non-Parcelable crash bug in `MainActivity.kt`.
   - Added lifecycle auto-locking (`onStop()` + `APP_LOCK_GRACE_MS = 30s`).
   - Added fail-closed "Forgot PIN?" recovery flow using device-credential verification (API 29+) or safe wipe-and-restore-from-`.ofbak` guidance (never bypasses App Lock!).
   - Added `onAuthenticationError` callback on `BiometricPrompt`.
6. **`.ofbak` Archive Format & Restore Safety:**
   - Implemented `OfbakArchiveManager` with `OFBK` magic, versioned JSON header, **AAD binding of header to AES-256-GCM ciphertext**, `PBKDF2WithHmacSHA256` (600,000 default iterations), unique 16-byte salt & 12-byte nonce, pure-Kotlin RFC 4648 Base64 (API 24+ & JVM test compatible), `benchmarkKdf`, and typed `OfbakException`s.
   - Added `FinanceRepository.exportOfbakArchive`, `previewOfbakRestore`, and atomic `restoreFromOfbakArchive` with schema compatibility rejection.
   - Preserved backward compatibility with legacy `.pwbackup` v1/v2 envelopes.
7. **SMS Transaction Parsing Foundation (v1.0):**
   - Removed unconditional `READ_SMS` auto-prompt from `MainActivity.onStart()` and added explicit `smsConsentGranted` DataStore preference.
   - Created isolated `SmsParserPipeline` with extensible `BankSmsParserAdapter` adapters (HDFC, ICICI, SBI, SBI Card, Axis, Kotak, IDFC FIRST, generic fallback), OTP/promo rejection, malformed/oversized message safety, SHA-256 duplicate fingerprinting, `toString()` raw-body redaction, and mandatory `userApproved = true` gate.
8. **Automated Tests:** Added `LedgerInvariantsTest`, `OfbakAndSecurityTest`, `SmsAdapterPipelineTest`, and updated `DatabaseMigrationTest` for schema v7.
9. **Engineering Documentation:** Added `ARCHITECTURE.md`, `ADR-0001-module-and-di-strategy.md`, `LEDGER_SPEC.md`, `DATABASE_SCHEMA.md`, `SECURITY_ARCHITECTURE.md`, `OFBAK_FORMAT_SPEC.md`, `SMS_PARSING.md`, and `TESTING_AND_RELEASE.md`.

## Remaining Work (Recommended Sprint 1+)

1. **Bundle Stitch Fonts Offline:** Add licensed `Albert Sans`, `Commissioner`, and `Source Code Pro` TTF/OTF variable fonts to `app/src/main/res/font/` and wire them into `Type.kt` (currently uses the existing bundled Google Sans Flex + JetBrains Mono to keep builds 100% offline).
2. **Wire `.ofbak` UI & Restore Preview Sheet in Settings:** Expose `exportOfbakArchive` / `previewOfbakRestore` / `restoreFromOfbakArchive` in `SettingsScreen.kt` (currently the existing `.pwbackup` UI launcher still works; `.ofbak` engine & repository APIs are complete and tested).
3. **SMS Consent Onboarding Screen:** Build the dedicated Stitch-styled onboarding/consent screen wired to `prefsRepo.setSmsConsentGranted(...)` and `SmsInbox` permission launcher, plus a Play-flavor build variant without `READ_SMS`/`RECEIVE_SMS`/`SEND_SMS` if submitting to Google Play.
4. **Device Instrumentation & Compose UI Test Pass:** Run `connectedDebugAndroidTest` and SQLCipher encryption-at-rest verification on a real device / emulator (Robolectric cannot exercise hardware `AndroidKeyStore`).
5. **Salary Dialog EPF/EPS Fields:** Expose the new `employeeEpfPaise`, `employerEpfPaise`, and `epsPaise` inputs in `PlanningDialogs.kt` so users can edit all three statutory buckets directly.
6. **Optional Modularization:** Extract physical Gradle modules (`:core:security`, `:domain:ledger`, `:domain:sms`) if multi-developer scaling requires compile-time visibility enforcement.

## Known Risks

- **Google Play `READ_SMS` approval is not guaranteed** — keep manual entry and CSV/PDF statement import as first-class flows.
- **`MainActivity.smsPermissions` launcher** is currently retained without an auto-call on `onStart()`; wire it to the explicit consent onboarding button in Sprint 1.
- **No hardware Keystore in Robolectric:** Keystore round-trips are verified as fail-closed in unit tests and should be tested on device/emulator before release.
- **`stitch_openfinance_android_redesign.zip`** remains untracked in the repository root — decide whether to store reference exports outside git or add to `.gitignore`.
