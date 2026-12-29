# OpenFinance — Sprint 0 Repository Assessment & Implementation Checklist

**Date:** 2026-12-29  
**Baseline commit:** `faefebe` (v1.0.52)  
**Design source of truth:** `stitch_openfinance_android_redesign.zip` (`openfinance_design_system.md` + 205 screen references)

## 1. Existing Repository Assessment

### Build & Toolchain
- **Gradle wrapper:** Gradle 9.3.1, configuration cache enabled
- **AGP:** 9.1.1, **Kotlin:** 2.2.10, **KSP:** 2.3.5
- **SDK targets:** `compileSdk = 37`, `targetSdk = 36`, `minSdk = 24`
- **Java compatibility:** JDK 21 runtime, `sourceCompatibility` / `targetCompatibility = 11`
- **UI:** Jetpack Compose BOM `2024.09.00`, Material 3 `1.5.0` (Expressive API), Navigation Compose `2.8.9` with `kotlinx-serialization` type-safe routes
- **Persistence:** Room `2.7.0` + SQLCipher `net.zetetic:sqlcipher-android:4.21.0` + `androidx.sqlite:sqlite:2.7.0`, exported schemas v3–v6
- **Preferences:** DataStore Preferences `1.1.7`
- **Background:** WorkManager `2.10.0`
- **Widgets:** Glance AppWidget + Material 3 `1.1.1`
- **Baseline verification:** `./gradlew :app:testDebugUnitTest --no-daemon` passed (33 tasks up-to-date)

### Module & Package Structure
Single `:app` module using Clean-Architecture-aligned package boundaries:
- `com.example.core.security` — `BackupCryptoManager`, `DatabaseKeyManager`, `KeystoreCryptoManager`, `PinHasher`, `ReceiptCryptoManager`
- `com.example.core.util` — `DateUtils`, `MoneyFormatter`
- `com.example.data.local` — `OpenFinanceDatabase`, `OpenFinanceDao`, `DatabaseEncryptionMigrator`, `PaymentLinkMigration`, entities (`CoreFinanceEntities`, `PlanningAndSyncEntities`, `InvestmentAndSocialEntities`, `FinanceEnums`, `OpenFinanceBackupPayload`)
- `com.example.data.preferences` — `UserPreferencesRepository` (real + decoy DataStores)
- `com.example.data.repository` — `FinanceRepository`, `DemoDataSeeder`
- `com.example.domain.engine` — `AccountingEngine`, `AnalyticsEngine`, `LoanEmiCalculator`, `SalaryCalculator`, `TransactionParserEngine`, `SmsInsightEngine`, `BankDiscoveryEngine`, `CsvStatementEngine`, `TaxEngine`, `CareerEngine`, `InvestmentEngine`, etc.
- `com.example.platform` — `SmsInbox` / `BankSmsReceiver`, `OpenFinanceNotificationListener`, `DriveBackup`, `GmailStatements`, `SalarySlips`, `EpfoSms`, `EpfoPassbookParser`, `LocalMcpServer`, `OpenFinanceWidgets`, `AlertWorker`, `AppUpdater`
- `com.example.ui` — `MainActivity`, `AppLockOverlay`, `OpenFinanceRoutes`, `theme/*`, `components/*`, `screens/{home,activity,insights,planning,settings}/*`

**Decision on modularization & DI:** Per the instruction *"Adapt the module structure to the actual repository. Avoid unnecessary modularization."* and *"Verify library compatibility before adding dependencies"*, Sprint 0 retains the single `:app` module with explicit package boundaries and constructor-based DI (`AppContainer` + `OpenFinanceViewModelFactory`) rather than forcing a 27-module split or Hilt plugin rewrite across AGP 9.1.1. See ADR-0001.

### Strengths Identified
1. SQLCipher-encrypted Room database (v6) with Android Keystore-wrapped 32-byte random passphrase and crash-recoverable plaintext-to-encrypted migration (`DatabaseEncryptionMigrator`).
2. `PinHasher` already uses PBKDF2-HMAC-SHA256 (210,000 iterations, 16-byte random salt, constant-time compare, legacy upgrade path, progressive lockout 30s→15m after 5 failures).
3. Monotonic (`elapsedRealtime()` + `BOOT_COUNT`) lockout resistant to wall-clock rollback within the same boot.
4. `BackupCryptoManager` already uses AES-256-GCM + PBKDF2-HMAC-SHA256 (600,000 iterations, random 16-byte salt, random 12-byte IV).
5. `AccountingEngine` properly excludes internal transfers and credit-card bill payments from income/expense, treats CC purchases as expenses, links refunds, and keeps savings goals out of net worth.
6. Type-safe Navigation Compose (`OpenFinanceRoute`) with adaptive `ShortNavigationBar` / `WideNavigationRail`.
7. Android Auto Backup is disabled (`allowBackup="false"`, full exclusion rules in `backup_rules.xml` and `data_extraction_rules.xml`).
8. Extensive existing test suite (45+ test files).

### Gaps, Bugs & Architectural Issues Found
| # | Area | Finding | Severity |
|---|------|---------|----------|
| G1 | **Design System** | `EmeraldLightColorScheme` / `EmeraldDarkColorScheme` use `#F6FAF7` / `#0A6B4F` / `#6B538C` instead of the Stitch tokens (`#FAF9F5` warm ivory, `#0F3D2E` forest green, `#EAECE4` muted sage, `#C9E86B` lime; dark `#121413` charcoal, `#7CD4A7` emerald, graphite layers). | High |
| G2 | **Typography & A11y** | `labelSmall`, `eyebrow`, and `dataSmall` use `11.sp` instead of the `12.sp` minimum. Stitch specifies `Albert Sans` / `Commissioner` / `Source Code Pro` (not currently bundled in `res/font`). | Medium |
| G3 | **Privacy Masking** | `UserPreferencesRepository` hardcodes `hideBalances = false // balance hiding removed app-wide`, disabling privacy masking for sensitive monetary values. | High |
| G4 | **Reusable State Components** | Missing a single reusable, theme-aware set of `Loading`, `Empty`, `Error`, `Offline`, and `PermissionDenied` state components. | Medium |
| G5 | **App Lock Lifecycle & Bug** | `MainActivity` stores `unlockedSession` without re-locking on background (`onStop()` + grace period). `decoyContainer` is stored in `rememberSaveable` (non-Parcelable — will crash on state save when non-null!). | Critical |
| G6 | **PIN Reset / Recovery** | `AppLockOverlay` has no accessible PIN reset / recovery flow explaining encrypted backup restore / wipe options. | High |
| G7 | **Database Integrity & Recovery** | No explicit `PRAGMA integrity_check` utility or safe failure/recovery state helper on `OpenFinanceDatabase`. | High |
| G8 | **Ledger Validation & EPF Separation** | `SalaryRecordEntity` stores a single `pfContributionPaise` without distinct `employeeEpfPaise`, `employerEpfPaise`, and `epsPaise` columns. No centralized atomic `LedgerValidator` enforcing all financial invariants before persistence. | High |
| G9 | **Backup `.ofbak` Format** | Current backup uses `.pwbackup` JSON envelope with **no GCM AAD binding** of header metadata (header fields can be altered without failing tag check until JSON validation), no `.ofbak` magic/header format, no schema compatibility rejection, no pre-restore preview/conflict analyzer, no PBKDF2 device benchmark helper, and no explicit interrupted-restore recovery report. | Critical |
| G10 | **SMS Consent & Parser Adapters** | `MainActivity.onStart()` launches `READ_SMS`/`RECEIVE_SMS` permission prompt immediately with no explicit consent onboarding gate. `TransactionParserEngine` uses monolithic regexes rather than extensible bank-specific parser adapters with explicit unknown-format fallback and isolated review models. | High |
| G11 | **Documentation** | Only `README.md` exists; missing architecture, ADR, ledger spec, DB schema, security spec, PIN spec, `.ofbak` format spec, PBKDF2 parameters, SMS parser docs, privacy/permission docs, testing and build/release docs. | Medium |

## 2. Sprint 0 Implementation Checklist

- [x] **Discovery & Assessment** — Inspect repo, toolchain, Stitch design system, security, DB, SMS, and tests.
- [ ] **Design System & Reusable UI States**
  - [ ] Align default light/dark schemes (`EmeraldLightColorScheme` / `EmeraldDarkColorScheme`) and `FinancialColors` to Stitch tokens (`#FAF9F5`, `#0F3D2E`, `#EAECE4`, `#C9E86B`; dark `#121413`, `#181B19`/`#1F2320`/`#282D29`, `#7CD4A7`).
  - [ ] Enforce `>= 12.sp` floor in `Type.kt` (`labelSmall`, `eyebrow`, `dataSmall`) and preserve tabular numerals (`tnum`). Keep font configuration ready for `Albert Sans` / `Commissioner` / `Source Code Pro` (using bundled variable fonts offline with clear documentation).
  - [ ] Restore working `hideBalances` privacy masking preference toggle (default `false`, persisted in DataStore).
  - [ ] Add reusable `OpenFinanceStateViews` (`LoadingState`, `EmptyState`, `ErrorState`, `OfflineState`, `PermissionDeniedState`) with `>= 48.dp` touch targets and accessibility semantics.
- [ ] **Financial Domain, Ledger Validation & EPF Separation**
  - [ ] Add Room migration **6 → 7** adding `employeeEpfPaise`, `employerEpfPaise`, and `epsPaise` to `salary_records` (default `0`, backward compatible). Update `OpenFinanceDatabase` schema export (`7.json`) and tests.
  - [ ] Add pure-domain `LedgerValidator` enforcing atomic invariants (amount > 0, distinct transfer accounts, CC bill payment classification, loan EMI principal + interest separation, salary gross − deductions = net reconciliation, EPF/EPS separation, savings goals non-asset-duplication).
  - [ ] Add `LedgerReconciliation` helpers for duplicate transaction detection and zero/empty-dataset verification.
  - [ ] Enforce `LedgerValidator` inside `FinanceRepository` mutating operations.
- [ ] **Database Integrity & Four-Digit App Lock Hardening**
  - [ ] Add `DatabaseIntegrityChecker` (`PRAGMA integrity_check`, schema check, safe failure recovery status).
  - [ ] Fix `decoyContainer` `rememberSaveable` crash bug in `MainActivity.kt` (use `remember` or holder).
  - [ ] Add lifecycle auto-lock (`onStop()` timestamp + configurable grace timeout; immediate lock on task backgrounding).
  - [ ] Enhance `AppLockOverlay` with accessible recovery/reset flow dialog ("Forgot PIN?") and biometric error/fallback handling + accessible 48dp touch targets.
- [ ] **`.ofbak` Encrypted Archive Format & Restore Pipeline**
  - [ ] Create `OfbakArchiveManager` (`OFBK` magic header, format version, DB schema version, app schema version, KDF id `PBKDF2WithHmacSHA256`, iteration count, 16-byte random salt, 12-byte random nonce, creation timestamp, **AAD binding** of canonical header bytes to AES-256-GCM ciphertext).
  - [ ] Keep `BackupCryptoManager` backward-compatible with legacy `.pwbackup` v1/v2 envelopes while routing new `.ofbak` archives through `OfbakArchiveManager`.
  - [ ] Add `Pbkdf2Benchmark` helper to measure iteration latency and choose/verify a defensible iteration count.
  - [ ] Add `BackupRestorePreview` (record counts, schema compatibility check, conflict analysis) and transactional `restoreFromOfbak` with interrupted-restore recovery guarantees.
  - [ ] Never delete user-saved external archive files during app wipe/delete flows.
- [ ] **SMS Transaction Parsing Foundation (v1.0)**
  - [ ] Remove unconditional `READ_SMS` auto-prompt on `MainActivity.onStart()`; add explicit SMS consent state in `UserPreferencesRepository` (with manual-entry-first fallback and Play Store restricted-permission compliance notes).
  - [ ] Create extensible `BankSmsParserAdapter` registry in `com.example.domain.sms` (HDFC, ICICI, SBI, Axis, Kotak, IDFC FIRST, Generic Fallback) with strict OTP/promo exclusion, malformed-input safety, confidence scoring, duplicate detection, and explicit `ReviewDecision` isolation before entering the ledger.
- [ ] **Automated Tests**
  - [ ] Mandatory financial ledger tests (`LedgerInvariantsTest`): transfer exclusion, CC repayment non-double-counting, loan principal/interest separation, salary reconciliation, EPF/EPS separation, savings-goal non-double-counting, atomic transaction rollback, duplicate detection, empty dataset zeros.
  - [ ] Mandatory security tests (`OfbakAndSecurityTest`): DB encryption init & integrity check, key protection failure path, 4-digit PIN verification & lockout, `.ofbak` round-trip, PBKDF2 compatibility, wrong password, tampered header (AAD) & tampered ciphertext, unsupported schema version, interrupted restore recovery, legacy `.pwbackup` compatibility.
  - [ ] Mandatory SMS tests (`SmsAdapterPipelineTest`): valid debit, valid credit, unsupported bank fallback, malformed SMS, OTP rejection, promo rejection, duplicate detection, ambiguous transaction review (no unintended ledger insertion), consent/permission denial & revocation behavior.
  - [ ] Room migration 1→7 test update.
- [ ] **Documentation & Handoff**
  - [ ] `docs/ARCHITECTURE.md` (architecture + module/package map)
  - [ ] `docs/ADR-0001-module-and-di-strategy.md`
  - [ ] `docs/LEDGER_SPEC.md`
  - [ ] `docs/DATABASE_SCHEMA.md`
  - [ ] `docs/SECURITY_ARCHITECTURE.md` (includes 4-digit PIN spec)
  - [ ] `docs/OFBAK_FORMAT_SPEC.md` (includes PBKDF2 parameters & compatibility)
  - [ ] `docs/SMS_PARSING.md` (includes supported formats, Google Play `READ_SMS` policy notes)
  - [ ] `docs/TESTING_AND_RELEASE.md`
  - [ ] `docs/SPRINT0_HANDOFF.md`
