# OpenFinance — Sprint 2 Handoff

**Date:** 2026-12-29  
**Pre-modification assessment:** [SPRINT02_ASSESSMENT.md](SPRINT02_ASSESSMENT.md)

## 1. Implemented in Sprint 2

- **Account Engine (`AccountEngine.kt`):**
  - Exact integer-paise signed effects, `balanceAsOfMillis`, `accountLedgerWithRunningBalances` (with search & date filters), and `reconcileStatementBalance` (discrepancy detection without rewriting history).
  - Atomic `archiveAccount`, `reactivateAccount`, and `recordBalanceAdjustment` in `FinanceRepository.kt` + `SettingsViewModel.kt`.
  - Fixed `SettingsScreen.kt` bug where "Archive account" previously called soft-delete instead of `isArchived = true`; now supports both archive and reactivate.
- **Credit Card Engine (`CreditCardEngine.kt`):**
  - Added `isArchived` to `CreditCardEntity` (Room v8).
  - Deterministic `generateStatement` and `generateHistoricalStatements` separating opening balance, purchases, refunds, fees/interest, payments, closing balance, minimum due (pure `BigDecimal`), total due, unbilled spend, available credit, and over-limit state.
  - Added ±24h duplicate repayment guard (`hasDuplicateRepayment`) inside `FinanceRepository.recordCreditCardPayment`.
  - Enforced sensitive-data minimization in `LedgerValidator.validateCreditCard` (rejects full PAN / CVV).
  - Fixed `PlanningScreen.kt` bug where archiving a credit card previously soft-deleted it; now preserves history and supports reactivation.
- **Loan & EMI Engine (`LoanEngine.kt`, `LoanEmiCalculator.kt`):**
  - Added `status` (`ACTIVE`, `OVERDUE`, `CLOSED`, `FORECLOSED`) to `LoanEntity` (Room v8).
  - Upgraded `LoanEmiCalculator.calculateMonthlyEmiPaise` from `Double.pow` to pure `BigDecimal` (`MathContext.DECIMAL128`).
  - Added `overdueInstallments`, `resolveStatus`, `planPartialPrepayment` (without altering past payment history), and `interestComparison`.
  - Added atomic `FinanceRepository.recordLoanPrepayment` and `FinanceRepository.forecloseLoan` (principal payoff `TRANSFER` + optional foreclosure charge `EXPENSE` + `FORECLOSED` status) + `PlanningViewModel` wrappers.
- **Database Migration 7 → 8 & `.ofbak` v8 Compatibility:**
  - Added non-destructive `MIGRATION_7_8` in `OpenFinanceDatabase.kt`, bumped `OfbakArchiveManager.CURRENT_DB_SCHEMA_VERSION = 8`, exported `8.json`, and updated `DatabaseMigrationTest.kt` to verify **1 → 8**.
- **Comprehensive Tests (`Sprint2AccountsCardsLoansTest.kt`):**
  - Full Account, Credit Card, Loan, reconciliation, duplicate-repayment, CVV/PAN rejection, prepayment/foreclosure, and `.ofbak` v8 round-trip tests.
- **Documentation:**
  - [ACCOUNT_ENGINE_SPEC.md](ACCOUNT_ENGINE_SPEC.md), [CREDIT_CARD_ENGINE_SPEC.md](CREDIT_CARD_ENGINE_SPEC.md), [LOAN_ENGINE_SPEC.md](LOAN_ENGINE_SPEC.md), updated `ARCHITECTURE.md`, `DATABASE_SCHEMA.md`, `TESTING_AND_RELEASE.md`.

## 2. Verification Results
- **Unit & Robolectric suite (`:app:testDebugUnitTest`):** `TOTAL=211 FAILURES=0 ERRORS=0 SKIPPED=0` (all 208 Sprint 0.1/1 tests + 3 new comprehensive suites in `Sprint2AccountsCardsLoansTest.kt`).
- **Build (`:app:assembleDebug`):** `BUILD SUCCESSFUL in 48s` (`app/build/outputs/apk/debug/app-debug.apk`).
- **Wireless device testing (`Nothing Phone 4b / A009P`, Android 17.0, `adb-00365767F005601-52ozNz._adb-tls-connect._tcp`):**
  - Paired cleanly via `adb pair 172.16.222.112:46125`.
  - Installed `app-debug.apk` wirelessly (`Success` in 12s) and launched via `agent-device`.
  - Confirmed live **Home** screen rendering with the new offline **Albert Sans**, **Commissioner**, and **Source Code Pro** typography and tabular INR figures.
  - Confirmed live **Activity → Filters** showing **Type**, **Sort**, **Source** (`All sources`, `Manual`, `Notification`, `CSV Import`, scrollable `SMS Paste`, `SMS Inbox`), and **Account** filters.
  - Confirmed live **Transaction Inspect** sheet showing **Duplicate**, **Track IOU**, **Edit**, and **Delete** actions.
  - Confirmed live SQLCipher encrypted database (`1e 02 60 56 ...`) with WAL updated cleanly at `17:15` after Room v7 → v8 migration and zero crashes/DB errors in `logcat`.
  - Note: Phone screen auto-locked before tapping into Settings; unlock to manually browse `.ofbak` and SMS consent dialogs in Settings if desired.
