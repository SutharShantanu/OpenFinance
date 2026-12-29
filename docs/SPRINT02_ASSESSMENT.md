# OpenFinance — Sprint 2 Assessment: Accounts, Credit Cards & Loans Engine

**Date:** 2026-12-29  
**Baseline:** Sprint 0.1 & Sprint 1 complete — **208/208 passing unit tests**, debug APK built, `Nothing A009P` (`00365767F005601`, Android 17.0) reconnected.

## 1. Existing Implementation Inventory

### Entities & Persistence (Room v7, SQLCipher)
- `AccountEntity`: `id`, `name`, `type`, `institution`, `lastFourDigits`, `openingBalancePaise`, `reconciliationOffsetPaise`, `balanceProvenance`, `isArchived`, `interestRateBps`, sync metadata.
- `CreditCardEntity`: `id`, `bankName`, `nickname`, `lastFourDigits`, `creditLimitPaise`, `billingDayOfMonth`, `dueDayOfMonth`, `statementBalancePaise`, `minimumDuePaise`, `manualOutstandingAdjustmentPaise`, `lastStatementMillis`, sync metadata.
- `LoanEntity`: `id`, `name`, `lender`, `loanType`, `originalPrincipalPaise`, `verifiedOutstandingPaise`, `interestRateBps`, `rateType`, `emiAmountPaise`, `startDateMillis`, `tenureMonths`, `paidInstallments`, `paymentDayOfMonth`, `linkedAccountId`, `verifiedAsOfMillis`, `@Ignore installmentPayments`.

### Existing Engines & Repository APIs
- `AccountingEngine`: `computeAccountBalancePaise`, `computeCreditCardSummary`, `computeMonthlyCashFlow`, `debtPosition`, `computeNetWorthPaise`.
- `LoanEmiCalculator`: `calculateMonthlyEmiPaise`, `generateSchedule`, `estimatedOutstandingPaise`, `effectiveOutstandingPaise`, `totalInterestRemainingPaise`, `simulateEarlyRepayment`.
- `LoanPayments.kt`: `installmentDate`, `installmentNear`, `withPayments`, `upcomingInstallments`, `EmiReceiptMatcher`.
- `FinanceRepository`: `saveAccount`, `deleteAccountSoft`, `applyConfirmedBalance`, `saveCreditCard`, `deleteCreditCardSoft`, `recordCreditCardPayment`, `linkCardBillPayment`, `saveLoan`, `deleteLoanSoft`, `markNextEmiPaid`, `unlinkLoanPayment`.
- `LedgerValidator`: transaction, loan EMI split, salary/EPF/EPS, goal, and recurring validation.

## 2. Gaps Identified for Sprint 2

| ID | Area | Gap | Plan |
|---|---|---|---|
| S2-1 | **Accounts Engine** | No dedicated account running-balance timeline, historical balance-as-of, discrepancy detector, archive/reactivate repository helpers, or `LedgerValidator.validateAccount`. | Create `AccountEngine.kt`, add `archiveAccount`/`reactivateAccount`/`recordBalanceAdjustment`, enforce `validateAccount` in `saveAccount`. |
| S2-2 | **Credit Cards Engine** | No `isArchived` column on `CreditCardEntity`, no cycle-by-cycle `CreditCardStatement` generator (opening/purchases/refunds/fees/payments/closing/min due/available credit), no `validateCreditCard` (incl. CVV/full-PAN guard), no duplicate-repayment guard. | Add `isArchived` (DB v8), create `CreditCardEngine.kt`, enforce `validateCreditCard` in `saveCreditCard`, add `archiveCard`/`reactivateCard`/`recordCardPaymentValidated`. |
| S2-3 | **Loans Engine** | `calculateMonthlyEmiPaise` uses `Double.pow`; no `status` column (`ACTIVE`/`OVERDUE`/`CLOSED`/`FORECLOSED`); no `overdueInstallments` query; no atomic `applyLoanPrepayment` or `forecloseLoan`; no `validateLoan`. | Upgrade EMI math to `BigDecimal` (`MathContext.DECIMAL128`), add `status` (DB v8), create `LoanEngine.kt` for status/overdue/prepayment/foreclosure, wire into `FinanceRepository` + `PlanningViewModel`. |
| S2-4 | **Ledger Invariants** | `LedgerValidator` lacks `validateAccount`, `validateCreditCard`, and `validateLoan`. | Extend `LedgerValidator.kt` while keeping 100% backward compatibility. |
| S2-5 | **DB Migration & Backup** | Schema v7 → v8 needed for `credit_cards.isArchived` and `loans.status`. | Add non-destructive `MIGRATION_7_8`, export `8.json`, update `OfbakArchiveManager.CURRENT_DB_SCHEMA_VERSION = 8`, test migration v1 → v8. |
| S2-6 | **UI Integration** | Expose account archive/reactivate, card archive/available-credit/statement view, and loan overdue/prepayment/foreclosure actions inside existing Settings & Planning ViewModels/UI without duplicating screens. | Wire directly into `SettingsViewModel` & `PlanningViewModel` (and keep existing UI workflows untouched). |
