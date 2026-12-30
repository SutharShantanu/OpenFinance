# OpenFinance — Sprint 4 Assessment (Salary & Income Engine)

**Date:** 2026-12-30  
**Branch:** `stitch_revamp`  
**Baseline:** Room v8 (SQLCipher), `215` passing unit tests across `53` suites (`0` failures), `app-debug.apk` verified on Nothing A009P (Android 17.0).

## 1. Existing Functionality Found
- **Entity (`PlanningAndSyncEntities.kt`):** `SalaryRecordEntity` with flat columns plus DB v7 statutory fields (`employeeEpfPaise`, `employerEpfPaise`, `epsPaise`).
- **Domain Engines:**
  - `SalaryCalculator.kt` — annual CTC split, increment bps, allocation, growth projection (note: `projectFutureCompensation` and `annualGrowthRatePercent` used `Double` ratios).
  - `CareerEngine.kt` — monthly trend, CTC split, EPFO summary, milestone timeline, `nextSalaryMillis`.
  - `LedgerValidator.kt` — `validateSalaryRecord` and `reconcileSalary` keeping Employee EPF, Employer EPF, and EPS distinct.
- **Integrations:**
  - `platform/drive/SalarySlips.kt` — Google Drive read-only payslip sync + PDFBox text extraction + offline PDF cache + `PdfRenderer` viewer.
  - `platform/files/EpfoPassbookParser.kt` — Keystore-encrypted EPFO passbook PDF parser keeping employee/employer/pension balances separate (excludes PII like UAN/DOB).
  - `platform/detection/EpfoSms.kt` — EPFO missed-call balance & monthly contribution SMS parser.
- **UI:**
  - `SettingsSection.SALARY` (`SettingsScreen.kt`) — 2-tab `[Salary, PF]` view, `CreateSalarySheet`, `MonthlyPaySection`, `SlipViewer`, `PfPanel`.
  - `InsightsCareerTab.kt` — CTC hero, monthly trend, EPFO summary, passbook PDF picker.

## 2. Missing / Incomplete Functionality & Bugs Found
1. **No flexible component-based salary structure:** Only flat totals existed; no Basic/HRA/Special/Conveyance/Medical/Bonus/Variable/Reimbursement/Employer-contribution/Employee-deduction breakdown distinguishing fixed vs variable and recurring vs one-time.
2. **No salary revision archival / effective-to / frequency:** `SalaryRecordEntity` lacked `effectiveToMillis`, `payFrequency`, `payDayOfMonth`, and `isArchived`.
3. **No unified non-salary Income Management:** No entities or UI for Freelance, Business, Rental, Interest, Dividends, Bonus, Reimbursement, or Other income sources with expected-vs-received tracking, partial payments, and overdue status.
4. **No local SAF Payslip persistence/review workflow:** Only Google Drive slips existed (stored in `index.json`); no Room-backed `payslip_records` linking local SAF/Drive/manual payslips to employers and periods with user-reviewed extraction.
5. **Salary reconciliation limitations:** `payMonths()` matched only a single nearest bank credit on a hardcoded `±3 day` window around day 3; lacked multi-credit, partial-credit, multi-account, delayed-credit, gross/deduction/net verification, and discrepancy reasons.
6. **EPF/EPS UI regression / privacy gap:** `PfPanel` passed only legacy `pfContributionPaise` (ignoring v7 `employeeEpfPaise`, `employerEpfPaise`, `epsPaise`), lacked persisted monthly contribution history with manual audit trail, and both `PfPanel` and `MonthlyPaySection` hardcoded `masked = false` instead of honoring `hideBalances`.
7. **No Annual Income Summary screen:** No actual-data-only annual breakdown with separate EPF/EPS buckets and YoY comparison (excluding tax/compliance per Sprint 4 scope).

## 3. Reuse Strategy (Zero Duplication)
- Keep `SalaryCalculator`, `CareerEngine`, `SalarySlips`, `EpfoPassbookParser`, `EpfoSms`, `LedgerValidator`, `CreateSalarySheet`, `SlipViewer`, and `InsightsCareerTab` intact.
- Extend `SettingsSection.SALARY` in place with segmented tabs: `Salary`, `Income`, `Payslips`, `Reconcile`, `EPF/EPS`, `Annual`.
- Reuse `ExpressiveConnectedButtonGroup`, `ExpressiveSegmentedItem`, `AmountText`, `SectionHeader`, `DayBadge`, `EmptyStateCard`, and `PdfRenderer`.
- Reuse `FinanceRepository.saveTransaction` / `LedgerValidator` so only **received** income creates `INCOME` transactions and updates account balances.

## 4. Database & Backup Changes (Room v8 → v9, forward-only)
- **`salary_records` (additive `ALTER TABLE` with defaults):**
  - `effectiveToMillis INTEGER` (nullable)
  - `payFrequency TEXT NOT NULL DEFAULT 'MONTHLY'`
  - `payDayOfMonth INTEGER NOT NULL DEFAULT 3`
  - `isArchived INTEGER NOT NULL DEFAULT 0`
  - `componentsJson TEXT NOT NULL DEFAULT '[]'`
- **New tables (all nullable/defaulted empty in `OpenFinanceBackupPayload`):**
  - `income_sources`
  - `income_entries`
  - `payslip_records`
  - `epf_contributions`
- **Backup compatibility:**
  - Bump `OpenFinanceBackupPayload.formatVersion = 3`, `OfbakArchiveManager.CURRENT_PAYLOAD_SCHEMA_VERSION = 3`, `MAX_SUPPORTED_PAYLOAD_SCHEMA_VERSION = 3`, `CURRENT_DB_SCHEMA_VERSION = 9`.
  - Older v1/v2 `.ofbak` and `.pwbackup` archives remain fully readable (`default = emptyList()`).
  - Both Merge and Replace restore modes handle all 4 new tables atomically inside `runInTransaction`.

## 5. Regression Risks & Mitigation
- **Risk:** Breaking Room v1→v8 migrations or existing `SalaryRecordEntity` rows.  
  **Mitigation:** Additive `ALTER TABLE` with safe defaults only; update `DatabaseMigrationTest` to verify v1→v9 migration preserves all seeded data and defaults.
- **Risk:** Double-counting employer EPF/EPS as cash income or duplicating salary credits during reconciliation.  
  **Mitigation:** Enforce via `SalaryReconciliationEngine`, `EpfEpsEngine`, and `IncomeEngine`; expected/scheduled records contribute `0L` to balances; reconciliation only inspects/links existing transactions unless user explicitly records a missing receipt.
- **Risk:** Sensitive payslip content leaking into logs.  
  **Mitigation:** Never log extracted PDF text or passwords; store only financial metadata and user-confirmed values in SQLCipher-encrypted Room.
- **Risk:** Breaking Google Drive payslips or `hideBalances` privacy mode.  
  **Mitigation:** Preserve `SalarySlips` API unchanged; pass `p.hideBalances` into `PfPanel`, `MonthlyPaySection`, and all new Salary/Income/Annual tabs.
