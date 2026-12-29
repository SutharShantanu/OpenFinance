# OpenFinance — Budget Engine Specification

- **Engine:** `BudgetEngine.kt` (`com.example.domain.engine`)
- **Calculations (exact integer paise / `BigDecimal`):**
  - `effectiveLimitPaise = max(0, limitPaise + rolloverCarriedPaise)`
  - `actualSpentPaise`: computed via `AccountingEngine.computeMonthlyBudgetSpentPaise` (confirmed expenses + credit-card purchases − linked/category refunds; excludes internal transfers, credit-card bill repayments, pending, and reversed entries).
  - `remainingPaise = effectiveLimitPaise - actualSpentPaise`
  - `consumedPercent = round(actualSpent * 100 / effectiveLimit)`
  - `dailyPacePaise = actualSpent / elapsedDays`
  - `projectedPeriodEndSpentPaise = dailyPacePaise * totalDays` (`isProjectionEstimate = true`)
- **Rollover modes (`BudgetRolloverMode`):**
  - `NONE`: carry-forward is `0L`.
  - `POSITIVE_ONLY`: carry-forward is `max(0, effectiveLimit - actualSpent)`.
  - `POSITIVE_AND_OVERSPEND`: carry-forward is signed `effectiveLimit - actualSpent`.
- **Alert deduplication:** `BudgetEngine.alertKey(budgetId, monthKey, thresholdPercent)` produces deterministic keys for 50% / 75% / 90% / 100% thresholds.
- **Duplication:** `FinanceRepository.duplicateBudget` clones a budget into the next period atomically with computed carry-forward.
