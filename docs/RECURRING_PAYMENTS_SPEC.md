# OpenFinance — Recurring Payments Engine Specification

- **Engine:** `RecurringPaymentsEngine.kt` (`com.example.domain.engine`)
- **Supported schedules:** `WEEKLY`, `MONTHLY`, `QUARTERLY`, `YEARLY` (preserving `RecurrenceFrequency` compatibility).
- **Date accuracy:**
  - Month-end anchor clamping ensures Jan 31 → Feb 28 (non-leap) or Feb 29 (leap year) → Mar 31 without drifting to the 28th permanently.
- **Execution correctness (`FinanceRepository.executeRecurringPayment`):**
  - Scheduled items never alter account balances until executed.
  - **Idempotency:** Deterministic key `bill:<scheduleId>@YYYY-MM-DD` stored on `TransactionEntity.paymentTarget` guarantees repeated execution for the same cycle returns `null` without creating duplicates.
  - **Atomicity:** Transaction creation + advancing `nextDueDateMillis` + stamping `lastPaidMillis` execute inside `database.withTransaction`.
  - Editing a schedule never silently modifies previously executed transactions.
