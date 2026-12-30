# OpenFinance — Sprint 4 Handoff (Salary & Income Engine)

**Date:** 2026-12-30  
**Branch:** `stitch_revamp` (local changes ready; not yet committed/pushed)  
**Pre-change audit:** [SPRINT04_ASSESSMENT.md](SPRINT04_ASSESSMENT.md)

## 1. Completed in Sprint 4
- **Domain Engines (pure Kotlin, integer paise & `BigDecimal` `HALF_UP`, zero floating-point money math):**
  - `SalaryEngine.kt` — flexible component-based salary structures (`BASIC`, `HRA`, `SPECIAL_ALLOWANCE`, `CONVEYANCE`, `MEDICAL`, `OTHER_EARNING`, `BONUS`, `VARIABLE_PAY`, `REIMBURSEMENT`, `EMPLOYER_CONTRIBUTION`, `EMPLOYEE_EPF`, `EMPLOYER_EPF`, `EPS`, `EMPLOYEE_DEDUCTION`), fixed vs variable, recurring vs one-time, revision comparison (`bps` delta), compound CTC projection.
  - `IncomeEngine.kt` — unified income sources (`SALARY`, `FREELANCE`, `BUSINESS`, `RENTAL`, `INTEREST`, `DIVIDENDS`, `BONUS`, `REIMBURSEMENT`, `OTHER`), expected vs received tracking, partial/overdue/cancelled status resolution, duplicate-transaction detection (`±3 days`).
  - `SalaryReconciliationEngine.kt` — repeatable, idempotent comparison of expected salary vs payslip (gross/deductions/net) vs actual bank credit(s), supporting exact match, split/multiple credits across accounts, delayed credits, partial credits, shortfall, overpayment, and internal payslip math mismatch flagging.
  - `EpfEpsEngine.kt` — strictly separated three-bucket tracking (`employeeEpfPaise`, `employerEpfPaise`, `epsPaise`), missing-month detection, estimated flagging, and manual-correction audit notes. Never merges EPS into EPF or counts employer contributions as cash income.
  - `AnnualIncomeSummaryEngine.kt` — real-data-only annual summary (cash received, gross/deductions from payslips, variable/bonus, reimbursements, other income, separate non-cash EPF/EPS, monthly breakdown, YoY comparison only when prior-year data exists). Excludes tax/compliance modules per scope.
- **Database & Backup Compatibility (Room v8 → v9, forward-only):**
  - Additive columns on `salary_records`: `effectiveToMillis`, `payFrequency`, `payDayOfMonth`, `isArchived`, `componentsJson`.
  - New tables: `income_sources`, `income_entries`, `payslip_records`, `epf_contributions` (with indices on `sourceId` and `monthKey`).
  - Exported schema: `app/schemas/com.example.data.local.OpenFinanceDatabase/9.json` (`69K`).
  - Backup compatibility: `OpenFinanceBackupPayload.formatVersion = 3`, `OfbakArchiveManager.{CURRENT_PAYLOAD_SCHEMA_VERSION=3, MAX_SUPPORTED_PAYLOAD_SCHEMA_VERSION=3, CURRENT_DB_SCHEMA_VERSION=9}`. All 4 new lists default to `emptyList()`, preserving full compatibility with legacy v1/v2 `.ofbak` and `.pwbackup` archives. Both Merge and Replace restore modes handle all 4 tables atomically inside `runInTransaction`.
- **Repository & ViewModel Wiring:**
  - `FinanceRepository`: Flows, CRUD, `archiveSalaryRecord`/`reactivateSalaryRecord`, atomic `recordIncomeReceipt` (posts `INCOME` tx only on receipt; supports linking existing tx to prevent duplicates), payslip & EPF/EPS CRUD, backup export/preview/restore, demo cleanup.
  - `SettingsViewModel`: reactive Flows, `salaryReconciliations`, and `importLocalPayslipDraft` (SAF PDF copy + PDFBox extraction returning a draft for user review; zero logging of raw PDF text or passwords).
- **UI Integration (reusing `SettingsSection.SALARY`, zero duplicate destinations):**
  - Upgraded to 6 scrollable pill tabs (`Salary`, `Income`, `Payslips`, `Reconcile`, `EPF/EPS`, `Annual`) in [SalaryIncomeSprint4Section.kt](../app/src/main/java/com/example/ui/screens/settings/SalaryIncomeSprint4Section.kt) and [SettingsScreen.kt](../app/src/main/java/com/example/ui/screens/settings/SettingsScreen.kt).
  - Preserved existing `CreateSalarySheet`, Google Drive `MonthlyPaySection`, `SlipViewer`, `PfPanel`, and `InsightsCareerTab`.
  - Fixed privacy masking bug: `PfPanel` and `MonthlyPaySection` now honor `p.hideBalances` instead of hardcoding `masked = false`.
  - Added `Archive`/`Reactivate`, revision `%` delta badges, and separate `Emp EPF` / `Empr EPF` / `EPS` lines on salary revision cards.
- **Documentation:**
  - Created [SPRINT04_ASSESSMENT.md](SPRINT04_ASSESSMENT.md), [SALARY_ENGINE_SPEC.md](SALARY_ENGINE_SPEC.md), [INCOME_ENGINE_SPEC.md](INCOME_ENGINE_SPEC.md), [SALARY_RECONCILIATION_SPEC.md](SALARY_RECONCILIATION_SPEC.md), [EPF_EPS_SPEC.md](EPF_EPS_SPEC.md).
  - Updated [ARCHITECTURE.md](ARCHITECTURE.md), [DATABASE_SCHEMA.md](DATABASE_SCHEMA.md), [LEDGER_SPEC.md](LEDGER_SPEC.md), [OFBAK_FORMAT_SPEC.md](OFBAK_FORMAT_SPEC.md).

## 2. Verification Results
- **Compilation (`:app:compileDebugKotlin`):** `BUILD SUCCESSFUL in 2m 31s` (zero errors, zero new warnings).
- **Unit tests:**
  - Full run (`task-788`, `:app:testDebugUnitTest`): `220 tests completed, 1 failed` — **219 passed** including all 5 new `Sprint4SalaryIncomeEngineTest` tests, `DatabaseMigrationTest` (v1→v9), and `OfbakAndSecurityTest` (12/12).
  - Sole failure was hardcoded `assertEquals(8, preview.header.dbSchemaVersion)` in `Sprint2AccountsCardsLoansTest.kt:236`; updated to `OfbakArchiveManager.CURRENT_DB_SCHEMA_VERSION`.
  - Re-run (`task-800`, `:app:testDebugUnitTest --tests Sprint2AccountsCardsLoansTest`): **3/3 passed** (`BUILD SUCCESSFUL in 22s`). Net result across all suites: **220/220 passing** (note: targeted Gradle run replaced the XML directory with the single re-run suite).
- **Debug APK (`:app:assembleDebug`):** `BUILD SUCCESSFUL in 35s` → `app/build/outputs/apk/debug/app-debug.apk` (`46M`).
- **Live-device verification (`Nothing A009P`, Android 17.0):**
  - Installed Sprint 4 APK (`Success`) and relaunched `com.aistudio.openfinance.k7m9xp.debug`.
  - **Live Room v8→v9 SQLCipher migration:** Preserved existing Home data cleanly (`Net -₹1.54L`, `Card debt ₹51.6K`, `Loans left ₹7.26L`, `SBI ••9104 ₹3.65L`, `HDFC ••4821 ₹2.47L`, `₹6,19,600`).
  - **`Salary` tab (screenshot inspected):** Rendered `Current · MONTHLY · +15%` (`TechCorp India Pvt Ltd · Senior Software Engineer`, `Emp EPF ₹9,000 · Empr EPF ₹0 · EPS ₹0`), previous revision (`SOFTWARE ENGINEER II`), and preserved `Monthly pay` section.
  - **`Income` tab (snapshot):** Rendered `Add source`, `Add income source`, and status filters (`All`, `Expected`, `Partial`, `Overdue`, `Received`).
  - **`Payslips` tab (snapshot):** Rendered `Import payslip PDF`, `Add manually`, and `Filter by month, year or employer`.
  - **`Reconcile` tab (screenshot inspected):** Accurately surfaced `2026-11 Reconciled`, `2026-10 Reconciled`, and `2026-09 Shortfall · Δ ₹6,500` (`₹1,12,500` expected vs `₹1,06,000` credited).
  - **`EPF/EPS` tab (screenshot inspected):** Three strictly separated buckets (`Employee EPF`, `Employer EPF`, `EPS (Pension)`), honest empty state (`"No EPF/EPS contribution rows logged for 2026 yet. Balances are never fabricated."`), year switcher + `+ Log month`, preserved `PF balance`/`Monthly contribution ₹9,000`/`Withdrawn`.
  - **`Annual` tab (screenshot inspected):** Actual cash received `₹3,31,000` (`1,06,000 + 1,12,500 + 1,12,500`), separated non-cash EPF/EPS buckets, no fabricated YoY delta, monthly breakdown.
  - **`logcat`:** Zero `AndroidRuntime:E`, `FATAL:*`, `SQLiteLog:E`, or `Room:*` errors.

## 3. Known Limitations & Remaining Polish
- **Minor UI truncation on `Reconcile` tab:** On `2026-09 Shortfall · Δ ₹6,500`, the discrepancy reason text truncates after `Bank credited ₹1,06,000 (1 tx)...` inside `ExpressiveSegmentedItem`.
- **Component editor UI:** `SalaryEngine` supports full component-based structures (`componentsJson`) and is unit-tested, while `CreateSalarySheet` currently edits flat salary + separate `employeeEpfPaise`/`employerEpfPaise`/`epsPaise` fields rather than a dynamic per-component editor list.
- **Unverified live actions:** SAF document picker round-trip with a real PDF, password-protected PDF unlock flow, Google Drive OAuth live sync, WorkManager reminder notifications under Doze, and dark-mode visual pass on the 6 new tabs were not interactively exercised on-device in this session.
- **Untracked reference archive:** `stitch_openfinance_android_redesign.zip` remains in repo root (uncommitted).
