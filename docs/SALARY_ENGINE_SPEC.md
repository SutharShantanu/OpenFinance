# OpenFinance — Salary Engine Specification

**Applies to:** `SalaryEngine.kt`, `SalaryRecordEntity` (Room v9), `SalaryCalculator.kt`, `CareerEngine.kt`

## 1. Component-Based Structure
`SalaryRecordEntity.componentsJson` stores a version-tolerant JSON array of `SalaryComponent` records supporting:
- **Earnings:** `BASIC`, `HRA`, `SPECIAL_ALLOWANCE`, `CONVEYANCE`, `MEDICAL`, `OTHER_EARNING`, `BONUS`, `VARIABLE_PAY`, `REIMBURSEMENT`
- **Deductions:** `EMPLOYEE_DEDUCTION`, `EMPLOYEE_EPF`
- **Employer Benefits (non-cash):** `EMPLOYER_CONTRIBUTION`, `EMPLOYER_EPF`, `EPS`

Each component specifies `isFixed`, `isRecurring`, and `period` (`MONTHLY`, `ANNUAL`, `ONE_TIME`).

## 2. Calculation Rules (Integer Paise / BigDecimal Only)
- **Monthly equivalent:** `MONTHLY` = amount; `ANNUAL` = `HALF_UP(amount / 12)`; `ONE_TIME` = `0L`.
- **Annual equivalent:** `MONTHLY` = `amount * 12`; `ANNUAL` / `ONE_TIME` = `amount`.
- **Monthly Gross:** `monthlyFixedEarnings + monthlyVariableEarnings`.
- **Estimated Monthly Net:** `(monthlyGross - monthlyOtherDeductions - monthlyEmployeeEpf).coerceAtLeast(0L)`.
- **Annual CTC:** `annualEarnings + annualEmployerContributions` (includes employer EPF & EPS, which are NOT cash received).
- **Revision comparisons:** Exact paise delta and basis points (`bps`) via `BigDecimal` `HALF_UP`.

## 3. Lifecycle & History Preservation
- Records support `effectiveDateMillis`, `effectiveToMillis`, `payFrequency`, `payDayOfMonth`, and `isArchived`.
- Archiving preserves full historical revisions for Career trends, reconciliation, and comparison without rewriting past entries.
