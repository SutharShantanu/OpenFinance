# OpenFinance — Money Lent & Borrowed (IOU) Engine Specification

- **Engine:** `IouEngine.kt` (`com.example.domain.engine`)
- **Accounting rules:**
  - Money lent (`DebtDirection.LENT`) is a **receivable**, never an expense.
  - Money borrowed (`DebtDirection.BORROWED`) is a **liability**, never income.
  - `IouSummary` tracks `totalReceivablePaise`, `totalPayablePaise`, `netPositionPaise = receivable - payable`, and `overdueCount`.
- **Principal vs interest separation (`FinanceRepository.settlePersonDebtWithInterest`):**
  - Principal repayment records a `TRANSFER` (`cat_settlement`) — never counted as income or expense!
  - Optional interest/fee component records separately as `INCOME` (`cat_interest`) for lent money or `EXPENSE` (`cat_bills`) for borrowed money.
  - `settledPaise` is clamped safely against `amountPaise` inside a DB transaction.
- **Net-worth non-double-counting:** `AccountingEngine.debtPosition` combines `lendingPositions` cleanly without double-counting settled items or duplicating Splitup balances.
