# OpenFinance — Savings Goals Engine Specification

- **Engine:** `SavingsGoalsEngine.kt` (`com.example.domain.engine`)
- **Critical invariant:** Savings goals are **virtual envelopes over existing assets**. They NEVER add extra assets to `AccountingEngine.computeNetWorthPaise`.
- **Virtual account allocation (`computeVirtualAllocation`):**
  - `ledgerBalancePaise`: actual bank account balance from the ledger.
  - `allocatedToGoalsPaise`: sum of goal earmarks.
  - `unallocatedAvailablePaise = ledgerBalancePaise - allocatedToGoalsPaise`.
- **Projections (`evaluateGoal`):**
  - Exact `progressPercent`, `remainingPaise`, `requiredMonthlyContributionPaise` (`CEILING`), `projectedShortfallPaise`, and `estimatedCompletionDateMillis` (`isEstimate = !isCompleted`).
- **Atomic operations:**
  - `FinanceRepository.addGoalContribution` adds positive contribution and updates completion state inside a DB transaction.
  - `FinanceRepository.withdrawGoalContribution` records a negative contribution entry, prevents over-withdrawal (`amountPaise <= savedAmountPaise`), and clears `isCompleted` if balance drops below target.
