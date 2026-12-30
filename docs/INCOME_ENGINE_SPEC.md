# OpenFinance — Income Engine Specification

**Applies to:** `IncomeEngine.kt`, `IncomeSourceEntity`, `IncomeEntryEntity` (Room v9), `FinanceRepository.recordIncomeReceipt`

## 1. Supported Income Sources
`SALARY`, `FREELANCE`, `BUSINESS`, `RENTAL`, `INTEREST`, `DIVIDENDS`, `BONUS`, `REIMBURSEMENT`, `OTHER`.

## 2. Expected vs Received Invariant
- `IncomeSourceEntity` and scheduled `IncomeEntryEntity` rows with status `EXPECTED` or `OVERDUE` **never** affect account balances or actual cash income.
- Only when the user invokes `recordIncomeReceipt(...)` does the received amount enter the ledger (creating a confirmed `INCOME` transaction, or linking to an existing imported transaction to avoid duplication).

## 3. Partial, Delayed & Overdue Handling
- `RECEIVED`: `receivedAmountPaise >= expectedAmountPaise && expectedAmountPaise > 0`.
- `PARTIAL`: `0 < receivedAmountPaise < expectedAmountPaise`.
- `OVERDUE`: `receivedAmountPaise == 0 && expectedDateMillis < nowMillis`.
- `EXPECTED`: `receivedAmountPaise == 0 && expectedDateMillis >= nowMillis`.
- `CANCELLED`: explicitly cancelled; excluded from pending totals.

## 4. Duplicate Detection
Before inserting a ledger transaction on receipt, `IncomeEngine.findPotentialDuplicateTransaction` checks for existing non-deleted `INCOME` transactions with matching `amountPaise`, optional matching `accountId`, and timestamp within `±3 days`. When found, the UI offers **Link existing** instead of posting a duplicate transaction.

## Categories

Every income type files under a built-in category; a test checks all of them.

| Type | Category |
|---|---|
| Salary | `cat_salary` |
| Freelance, Business, Bonus | `cat_freelance` |
| Interest, Dividends | `cat_interest` |
| Reimbursement | `cat_refund` |
| Rental, Other | `cat_other_income` |

One bank entry can be linked to one expected payment only.
