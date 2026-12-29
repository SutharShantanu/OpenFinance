# OpenFinance — Sprint 3 Handoff

**Date:** 2026-12-29  
**Pre-modification assessment:** [SPRINT03_ASSESSMENT.md](SPRINT03_ASSESSMENT.md)

## 1. Completed in Sprint 3
- **Budget Engine (`BudgetEngine.kt`):** Period-aware evaluation, transfer/CC-repayment/pending exclusion, CC-purchase & refund inclusion, daily pace & estimated projection (`isProjectionEstimate = true`), `BudgetRolloverMode` (`NONE`, `POSITIVE_ONLY`, `POSITIVE_AND_OVERSPEND`), alert deduplication keys, and atomic `FinanceRepository.duplicateBudget`.
- **Savings Goals Engine (`SavingsGoalsEngine.kt`):** Progress/remaining/required-monthly/shortfall/projected-completion math, virtual-allocation vs unallocated-cash summary (non-double-counting net worth!), and atomic `FinanceRepository.withdrawGoalContribution` with over-withdrawal protection.
- **Recurring Payments Engine (`RecurringPaymentsEngine.kt`):** Month-end and leap-year-safe advancement (`Jan 31 -> Feb 29 -> Mar 31`), preview schedule generator, and idempotent atomic `FinanceRepository.executeRecurringPayment` with `bill:<id>@YYYY-MM-DD` duplicate-execution prevention.
- **Financial Calendar Engine (`FinancialCalendarEngine.kt`):** Unified, timezone-aware, deduplicated event feed across Loan EMIs (skipping card EMIs billed inside statements), credit-card dues, recurring bills/income, goal deadlines, budget period boundaries, and IOU due dates.
- **Money Lent & Borrowed Engine (`IouEngine.kt`):** Receivable/payable summary, overdue tracking, principal-vs-interest settlement reconciliation, and atomic `FinanceRepository.settlePersonDebtWithInterest` (principal recorded as `TRANSFER`, interest/fee recorded separately!).
- **ViewModel integration:** Added `duplicateBudget`, `withdrawGoalContribution`, and `executeRecurringPayment` to `PlanningViewModel.kt`.
- **Database safety:** Zero destructive schema changes; builds cleanly on Room v8 (SQLCipher), preserving `.ofbak` and `.pwbackup` compatibility.
- **Tests (`Sprint3PlanningEngineTest.kt`):** Budget rollover/refunds/transfers/CC/pending, goal contribution/withdrawal & virtual net-worth invariant, leap-year/month-end/idempotent recurring execution, calendar deduplication & timezone support, and IOU principal/interest separation.
- **Documentation:** [BUDGET_ENGINE_SPEC.md](BUDGET_ENGINE_SPEC.md), [SAVINGS_GOALS_SPEC.md](SAVINGS_GOALS_SPEC.md), [RECURRING_PAYMENTS_SPEC.md](RECURRING_PAYMENTS_SPEC.md), [FINANCIAL_CALENDAR_SPEC.md](FINANCIAL_CALENDAR_SPEC.md), [IOU_ENGINE_SPEC.md](IOU_ENGINE_SPEC.md), updated `ARCHITECTURE.md` & `TESTING_AND_RELEASE.md`.

## 2. Verification Results
- **Unit tests (`:app:testDebugUnitTest`):** `215` tests across `53` suites — **`0` failures, `0` errors, `0` skipped** (`BUILD SUCCESSFUL in 53s`). Includes:
  - `Sprint3PlanningEngineTest`: 4/4 passed (budget rollover/refunds/transfers/CC/pending, goal contribution/withdrawal & virtual net-worth invariant, leap-year/month-end/idempotent recurring execution, calendar deduplication & timezone support, IOU principal/interest separation).
  - `Sprint2AccountsCardsLoansTest`: 3/3 passed.
  - `TransactionEngineSprint1Test`: 6/6 passed.
  - `LedgerInvariantsTest`: 7/7 passed.
  - `OfbakAndSecurityTest`: 12/12 passed.
  - `DatabaseMigrationTest`: 2/2 passed (Room v1→v8 migration).
  - `SmsAdapterPipelineTest`: 8/8 passed.
- **Compilation (`:app:compileDebugKotlin`):** `BUILD SUCCESSFUL in 2m 2s` (pre-existing deprecation warnings only).
- **Debug APK (`:app:assembleDebug`):** `BUILD SUCCESSFUL in 29s` → `app/build/outputs/apk/debug/app-debug.apk` (`46M`).
- **Wireless device verification (`Nothing Phone 4b / A009P`, Android 17.0, `adb-00365767F005601-52ozNz._adb-tls-connect._tcp`):**
  - Installed Sprint 3 debug APK (`Performing Streamed Install` → `Success`) and relaunched `com.aistudio.openfinance.k7m9xp.debug`.
  - **Settings → Security & Backups → Export encrypted archive (.ofbak):** Visually verified via screenshot — `Passphrase (min 8 chars)` fix renders cleanly alongside `Confirm passphrase`, PBKDF2-HMAC-SHA256 (600,000 iterations) + AES-256-GCM copy, `Cancel`, and `Create .ofbak`.
  - **Planning → Budgets:** Visually verified via screenshot (`₹6,19,600`, `₹2.07L/day`, wavy progress bars, `Rollover on` indicator on Shopping, `+ New Budget` FAB).
  - **Planning → Goals:** Verified via accessibility snapshot (`Ladakh Bike Trip`, `6-Month Emergency Fund`, `Odds · Loan`, `Contribute`).
  - **Planning → Bills:** Verified via accessibility snapshot (`House Rent`, `Due 03 Jan`, `₹24,000`, `Track`, `Ignore`, `Link`).
  - **Logcat:** Zero `AndroidRuntime:E`, `FATAL:*`, `SQLiteLog:E`, or `Room:*` errors.
  - **Not re-verified on Sprint 3 APK:** `Planning → Calendar`, `Cards`, and `Loans` tabs were not re-opened in this pass because the user switched foreground apps (`com.instagram.android`); `Cards` and `Loans` were previously verified on the Sprint 2 APK.

## 3. Remaining Gaps & Follow-Up
- **New Sprint 3 UI controls not yet wired in `PlanningScreen.kt` / `PlanningDialogs.kt`:** The domain engines, repository operations, and `PlanningViewModel` methods (`duplicateBudget`, `withdrawGoalContribution`, `executeRecurringPayment`) plus `FinanceRepository.settlePersonDebtWithInterest` are implemented and unit-tested, but do not yet have dedicated Compose buttons/sheets calling them from the UI.
- **Notifications/WorkManager:** Existing reminder infrastructure was preserved; end-to-end WorkManager scheduling under Doze/timezone changes was not live-tested.
- **Repository hygiene:** Untracked `stitch_openfinance_android_redesign.zip` remains in the repo root (reference archive).
