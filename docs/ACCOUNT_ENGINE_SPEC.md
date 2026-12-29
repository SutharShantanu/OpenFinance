# OpenFinance — Account Engine Specification

## Core Model (`AccountEntity`, `AccountEngine`)

- **Supported types:** `SAVINGS`, `CURRENT`, `CASH`, `DIGITAL_WALLET`, `FIXED_DEPOSIT`, `INVESTMENT`, `OTHER_ASSET` (plus legacy compatibility).
- **Exact balance formula (integer paise):**
  ```
  balance(account) = openingBalancePaise
                   + sum(signedEffectOnAccountPaise(tx))
                   + reconciliationOffsetPaise
  ```
  - `INCOME` / `REFUND` on bank account (`creditCardId == null`): `+amountPaise`
  - `EXPENSE` on bank account (`creditCardId == null`): `-amountPaise`
  - `TRANSFER`: `-amountPaise` on `accountId`, `+amountPaise` on `destinationAccountId` (never counted as income or expense)
  - `ADJUSTMENT`: signed `amountPaise` on `accountId`
  - `REVERSAL` / `PENDING` / `isDeleted`: `0L`
  - Credit card purchases (`creditCardId != null`): `0L` on bank accounts until repaid via a `TRANSFER`
- **Historical & running balances:**
  - `AccountEngine.balanceAsOfMillis(account, transactions, asOfMillis)`
  - `AccountEngine.accountLedgerWithRunningBalances(account, transactions, searchQuery, startMillis, endMillis, newestFirst)`
- **Reconciliation (never overwrites history):**
  - `AccountEngine.reconcileStatementBalance(account, transactions, reportedBalancePaise, asOfMillis)` returns `discrepancyPaise = reported - calculated`.
  - Resolving a discrepancy records an explicit, auditable `ADJUSTMENT` transaction via `FinanceRepository.recordBalanceAdjustment`.
- **Lifecycle:**
  - `archiveAccount` sets `isArchived = true` while preserving 100% of transaction history (fixed Sprint 2 bug where UI called soft-delete instead of archive).
  - `reactivateAccount` restores `isArchived = false`.
- **Validation (`LedgerValidator.validateAccount`):** non-blank name, valid `AccountType`, `lastFourDigits` max 4 numeric digits, non-negative `interestRateBps`.
