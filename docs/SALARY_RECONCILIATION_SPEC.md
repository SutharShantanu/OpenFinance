# OpenFinance — Salary Reconciliation Specification

**Applies to:** `SalaryReconciliationEngine.kt`, `PayslipRecordEntity`, `SettingsViewModel.salaryReconciliations`

## 1. Purpose
Repeatable, read-only, idempotent comparison of:
1. **Expected salary** (active `SalaryRecordEntity` effective for the worked month)
2. **Payslip** (local SAF/manual `PayslipRecordEntity` or Google Drive `SalarySlip`: gross, deductions, net)
3. **Actual bank credit(s)** (`TransactionEntity` rows attributed to the worked month — supports single, partial, multiple split credits across multiple accounts, and delayed credits)

## 2. Reconciliation Statuses
- `EXACT_MATCH`: single credit equals reference net (payslip net if present, else expected net).
- `MULTIPLE_CREDITS_MATCHED`: sum of 2+ credits (same or multiple accounts) equals reference net.
- `DELAYED`: amount matches reference net, but earliest credit is `> 5 days` after expected payday.
- `PARTIAL_CREDIT`: bank total `< reference net` (`<= 85%`).
- `SHORTFALL`: bank total `< reference net` (`> 85%`).
- `OVERPAID`: bank total `> reference net` (possible bonus, arrear, or reimbursement bundled into credit).
- `PENDING_CREDIT`: no matching bank credit yet.
- `NO_REFERENCE`: bank credit exists without a salary record or payslip net to compare against.

## 3. Non-Duplication Guarantee
- Reconciliation **never** mutates the database or inserts transactions automatically.
- Internal payslip consistency (`gross - deductions == net`) is flagged whenever both values are provided.
- Bonus/reimbursement credits are surfaced separately so they do not mask base-salary discrepancies.

## Which month a credit pays for

Set per salary record: paid in the following month (the default, and how every existing record behaves) or in the month worked. `PaySchedule` is the only place that decides it; reconciliation, the pay list and the career report all use it.

- A record applies from its own start month. Adding a revision changes later months only.
- In a month where the timing changes, a credit goes to the rule whose pay day is nearer.
- Pay due on day 28 or later may arrive up to 3 days into the next month and still counts for the month worked.
- Changing the setting never edits a bank entry, payslip or stored confirmation.
