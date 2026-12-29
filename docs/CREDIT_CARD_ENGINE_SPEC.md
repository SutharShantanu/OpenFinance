# OpenFinance — Credit Card Engine Specification

## Core Model (`CreditCardEntity`, `CreditCardEngine`)

- **Schema v8 addition:** `isArchived: Boolean = false` (non-destructive migration `MIGRATION_7_8`).
- **Sensitive-data minimization (`LedgerValidator.validateCreditCard`):**
  - Only the last 4 numeric digits (`lastFourDigits`) may be stored.
  - Full PAN numbers and CVV values are strictly rejected.
- **Statement generation (`CreditCardEngine.generateStatement`):**
  - Covers `[cycleStartMillis, cycleEndMillis]` deterministically from confirmed non-deleted transactions.
  - Separates `openingBalancePaise`, `purchasesPaise`, `refundsPaise`, `feesAndInterestPaise`, `paymentsPaise`, `closingBalancePaise`, `minimumDuePaise`, `totalDuePaise`, `unbilledPaise`, `availableCreditPaise`, and `isOverLimit`.
  - **Minimum due convention:** `5%` of positive closing balance, floored at `₹100` (`10,000 paise`), capped at `closingBalancePaise` (pure `BigDecimal` `HALF_UP` rounding).
  - **Available credit:** `creditLimitPaise - (closingBalancePaise + unbilledPaise + manualOutstandingAdjustmentPaise)`.
  - **Historical statements:** `generateHistoricalStatements(card, transactions, months, nowMillis)` chains closing balances chronologically.
- **Payments & duplicate protection:**
  - `FinanceRepository.recordCreditCardPayment` records repayments exclusively as `TRANSFER` with `isCreditCardBillPayment = true` (never creates a second expense!).
  - Blocks duplicate confirmed repayments of the same amount on the same card within ±24 hours (`CreditCardEngine.hasDuplicateRepayment`) unless explicitly overridden.
- **Archival:**
  - `archiveCreditCard` sets `isArchived = true`, preserving all statement and transaction history (fixed Sprint 2 bug in `PlanningScreen.kt` where archiving previously soft-deleted the card).
  - `reactivateCreditCard` restores `isArchived = false`.
