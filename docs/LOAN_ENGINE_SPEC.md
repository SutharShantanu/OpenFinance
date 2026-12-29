# OpenFinance — Loan & EMI Engine Specification

## Core Model (`LoanEntity`, `LoanEmiCalculator`, `LoanEngine`)

- **Schema v8 addition:** `status: String = "ACTIVE"` (`ACTIVE`, `OVERDUE`, `CLOSED`, `FORECLOSED`).
- **Precision & rounding conventions:**
  - All monetary values stored in integer **paise** (`Long`).
  - `LoanEmiCalculator.calculateMonthlyEmiPaise` uses pure **`BigDecimal`** with `MathContext.DECIMAL128` and `RoundingMode.HALF_UP` (zero floating-point `Double.pow`).
  - Reducing-balance monthly rate: `annualRateBps / 120_000` (`bps / 10,000 / 12`).
  - Final installment adjusts principal to close balance cleanly at `0L`.
  - Due date convention: `paymentDayOfMonth` clamped to the last valid day of each month (handles Feb 28/29 and 30-day months).
- **Principal vs interest separation:**
  - Every `AmortizationRow` separates `principalComponentPaise` and `interestComponentPaise` such that `principal + interest == emiPaise`.
  - **Only principal reduces outstanding liability.** Interest is tracked separately via `LoanEngine.interestComparison`.
- **Overdue & status resolution (`LoanEngine`):**
  - `overdueInstallments(loan, nowMillis)` returns unpaid installments whose due date is before `nowMillis`.
  - `resolveStatus(loan, nowMillis)` yields `FORECLOSED`, `CLOSED`, `OVERDUE`, or `ACTIVE`.
- **Partial prepayment (`FinanceRepository.recordLoanPrepayment`):**
  - Atomically records an optional bank-side `TRANSFER` (`paymentTarget = "loan_prepay:<id>"`), recalculates remaining principal & updated schedule (`LoanEngine.planPartialPrepayment`), and **never modifies previously recorded EMI payments**.
- **Foreclosure (`FinanceRepository.forecloseLoan`):**
  - Atomically records remaining principal payoff (`TRANSFER`), optional foreclosure charge separately as an `EXPENSE`, sets `verifiedOutstandingPaise = 0`, `paidInstallments = tenureMonths`, and `status = FORECLOSED`.
- **Validation (`LedgerValidator.validateLoan`):** non-blank name/lender, positive principal, non-negative rate bps, `tenureMonths >= 1`, `paidInstallments in 0..tenureMonths`, `paymentDayOfMonth in 1..31`, non-negative EMI.
