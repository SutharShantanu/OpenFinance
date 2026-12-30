# OpenFinance — Financial Ledger Specification

All monetary values are stored and calculated in exact integer minor units (**paise**, `Long`) using `BigDecimal` only when converting decimal strings or rates. Floating-point arithmetic is never used for ledger balances.

## Mandatory Invariants

1. **Internal Transfers Excluded from Cash Flow**  
   Transactions of type `TRANSFER` move funds between `accountId` and `destinationAccountId` and MUST NOT be counted as income or expense in monthly cash flow.

2. **Credit Card Purchases Count as Expenses**  
   A `TransactionEntity` with `type = EXPENSE` and `creditCardId != null` increases monthly expense and card unbilled/outstanding liability. It does NOT reduce any bank account balance directly.

3. **Bank-to-Card Repayments Never Double-Count Expenses**  
   A credit card bill repayment MUST have `type = TRANSFER`, `isCreditCardBillPayment = true`, and a non-null `creditCardId`. It decreases the source bank account balance and decreases credit card liability without creating a second expense.

4. **Loan EMI Principal & Interest Separation**  
   Every EMI payment separates `principalComponentPaise` and `interestComponentPaise` such that `principal + interest == emiAmountPaise`. **Only the principal component** reduces the outstanding loan liability (`LedgerValidator.applyLoanEmiPrincipalOnly`). Interest is tracked separately as an interest cost.

5. **Distinct Salary Components**  
   `SalaryRecordEntity` keeps `monthlyGrossPaise`, `deductionsPaise` (non-PF deductions like TDS/PT), and `actualInHandPaise` (net credited salary) distinct. Net salary cannot exceed gross salary. `LedgerValidator.reconcileSalary` reports exact `variancePaise`.

6. **Separate Statutory EPF & EPS Buckets**  
   Added in Room schema v7:
   - `employeeEpfPaise`: Employee EPF contribution (deducted from gross salary)
   - `employerEpfPaise`: Employer EPF share (non-cash retirement benefit)
   - `epsPaise`: Employer EPS pension share (tracked separately from withdrawable EPF corpus)
   Legacy `pfContributionPaise` is preserved for backward compatibility and migrated into `employeeEpfPaise` when upgrading from v6 → v7.

7. **Savings Goals Are Virtual Allocations**  
   `SavingsGoalEntity` and `GoalContributionEntity` represent virtual earmarks within existing bank assets. They are NEVER added to `AccountingEngine.computeNetWorthPaise` as extra assets.

8. **Scheduled Recurring Items Are Non-Posting**  
   `RecurringPaymentEntity` records future schedules/reminders only. They do not mutate account balances or cash flow until an actual transaction is recorded/linked by the user.

9. **Empty Datasets & Zero Truth**  
   Empty repositories always report `0L` for income, expenses, savings, cash, debt, and net worth. No fabricated history or placeholder chart series are generated.

10. **Atomic Validation & Rollback**  
    Mutations in `FinanceRepository` run inside `database.withTransaction { ... }` and invoke `LedgerValidator` before writing. Invalid entries throw `IllegalArgumentException` and roll back atomically.

11. **Duplicate Detection & Reconciliation**  
    SMS/CSV ingestion checks both deterministic message fingerprints (SHA-256 of sender + normalized body + 5-minute bucket) and transaction overlap (amount + direction + ±15-minute window + merchant/account hint). Potential duplicates are never auto-posted as confirmed expenses.

12. **Lending & Refunds**  
    - `REFUND` transactions linked to an original expense reduce net spend for that category and overall budget.
    - Categories `cat_lent`, `cat_borrowed`, `cat_settlement`, and `cat_pf` are excluded from operating income/expense cash flow.
    - `REVERSAL` and `PENDING` transactions are excluded from confirmed cash flow and balances.

13. **Transaction Lifecycle Updates (Sprint 1)**  
    - `TransactionEditorSheet` honors `initialType`, labels the primary action dynamically (`"Save ${selectedType.label}"`), and runs `LedgerValidator.validateTransaction` before saving.
    - `ActivityViewModel.duplicateTransaction` creates a fresh independent copy with a new UUID and cleared `paymentTarget` / `paymentInstallment` / `linkedTransactionId` links so duplicating never corrupts loan/card payment reconciliation.
    - Editing or soft-deleting any transaction immediately recalculates dependent account balances, credit-card outstanding amounts, and monthly cash flow from live Room flows.
    - `ActivityFilterState` supports filtering by `TransactionSource` alongside search, type, account, category, tag, amount range, date range, and sort order.
    - Planning UI (`SalaryEditorSheet`) exposes separate validated fields for `employeeEpfPaise`, `employerEpfPaise`, and `epsPaise`.

14. **Salary & Income Engine Invariants (Sprint 4)**  
    - Flexible component-based salary structures (`SalaryEngine`) use pure integer paise and `BigDecimal` `HALF_UP` rounding (no floating-point money math).
    - Expected/scheduled income (`IncomeSourceEntity` / `IncomeEntryEntity`) NEVER modifies account balances or actual cash income until explicitly received via `FinanceRepository.recordIncomeReceipt`.
    - Duplicate-transaction detection checks `INCOME` transactions within `±3 days` with matching amount/account before inserting a new ledger entry on receipt.
    - Salary reconciliation (`SalaryReconciliationEngine`) is read-only and idempotent — compares expected salary, payslip (gross/deductions/net), and bank credit(s) (single, split across multiple accounts, partial, delayed) without auto-creating transactions.
    - `EpfEpsEngine` keeps `employeeEpfPaise`, `employerEpfPaise`, and `epsPaise` strictly separated; EPS is never merged into `totalEpfOnlyPaise`, and employer contributions are never counted as bank cash income.
    - `AnnualIncomeSummaryEngine` aggregates only real recorded data (never synthetic figures or prior-year estimates when prior-year data is absent).
