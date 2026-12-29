# OpenFinance — Financial Calendar Engine Specification

- **Engine:** `FinancialCalendarEngine.kt` (`com.example.domain.engine`)
- **Unified event kinds (`CalendarEventKind`):**
  - `EMI`, `CREDIT_CARD_DUE`, `RECURRING_EXPENSE`, `RECURRING_INCOME`, `GOAL_DEADLINE`, `BUDGET_BOUNDARY`, `IOU_DUE`
- **Deduplication:** Deterministic key `<KIND>:<sourceId>:YYYY-MM-DD` (timezone-aware via `TimeZone` parameter) prevents duplicate events from repeated sources.
- **Isolation:** Calendar events are read-only projections; they never mutate account balances.
- **Filtering:** `filterForMonth(events, monthKey, kinds)` supports month view, agenda filtering, and overdue tracking.
- Card EMIs billed inside credit-card statements are excluded from separate EMI events to prevent duplicate reminders.
