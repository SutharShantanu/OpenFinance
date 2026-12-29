# OpenFinance — Sprint 3 Assessment: Financial Planning Engine

**Date:** 2026-12-29  
**Baseline:** Sprint 2 complete — **211/211 passing unit tests**, debug APK built and wirelessly verified on `Nothing Phone 4b / A009P` (Android 17.0), Room schema v8 (SQLCipher).

## 1. Existing Planning Capabilities Inventory
- **Entities (Room v8, no destructive changes needed):**
  - `BudgetEntity`: `name`, `categoryId`, `periodType`, `monthKey`, `limitPaise`, `rolloverEnabled`, `rolloverCarriedPaise`, `alert50/75/90/100`.
  - `SavingsGoalEntity` & `GoalContributionEntity`: `targetAmountPaise`, `savedAmountPaise`, `deadlineMillis`, `isCompleted`, `completedAtMillis`, contribution history linked to `goalId` & optional `accountId`.
  - `RecurringPaymentEntity`: `title`, `type`, `amountPaise`, `frequency`, `nextDueDateMillis`, `accountId`, `categoryId`, `reminderDaysBefore`, `isConfirmed`, `isActive`, `lastPaidMillis`.
  - `PersonDebtEntity`: `personName`, `direction` (`LENT`/`BORROWED`), `amountPaise`, `settledPaise`, `dueMillis`, `linkedTransactionId`, `note`.
- **Existing Engines:**
  - `AccountingEngine.computeMonthlyBudgetSpentPaise` (net confirmed spend, refunds, splits, excludes transfers/CC bill payments/pending/reversed).
  - `PlanningEngine` (safe-to-spend, envelope summary, Monte Carlo goal simulator, save-vs-loan comparison).
  - `BillPlanner` (this month / next month grouping for recurring, card bills, EMIs).
- **Existing UI:** `PlanningScreen.kt` (Budgets, Cards, Loans, Goals, Bills, Calendar pill tabs), `PlanningDialogs.kt`, `PlanningViewModel.kt`, `ActivityDebtsAndInspect.kt` (IOUs).

## 2. Gaps Addressed in Sprint 3
1. **Budget Engine (`BudgetEngine.kt`):** Period-aware evaluation (monthly/weekly/custom), spending pace, clearly-marked estimated period-end projection, positive-only vs overspend rollover math, threshold alert dedupe keys, budget duplication helper.
2. **Savings Goals Engine (`SavingsGoalsEngine.kt`):** Progress/remaining/required-monthly/projected-completion/shortfall math, virtual-allocation vs available-cash summary (never adding assets to net worth!), atomic **withdrawal** & reversal repository operations.
3. **Recurring Payments Engine (`RecurringPaymentsEngine.kt`):** Leap-year and month-end-safe date advancement (daily/weekly/biweekly/monthly/quarterly/yearly), idempotent atomic `executeRecurringPayment` creating a traceable ledger transaction with duplicate-execution prevention.
4. **Financial Calendar Engine (`FinancialCalendarEngine.kt`):** Single deduplicated event feed combining EMIs, card due dates, recurring expenses/income, salary dates, goal milestones, budget boundaries, and IOU due dates with month/agenda/overdue/type filters.
5. **Money Lent & Borrowed Engine (`IouEngine.kt`):** Receivable/payable aggregation, overdue detection, principal-vs-interest settlement reconciliation ensuring non-double-counting in net worth.
6. **Repository & ViewModel Integration:** Atomic `withdrawGoalContribution`, `executeRecurringPayment` (idempotent), `duplicateBudget`, `settlePersonDebtWithInterest` in `FinanceRepository.kt` + `PlanningViewModel.kt`.
7. **Zero Schema Bump Required:** All Sprint 3 capabilities build cleanly atop the existing Room v8 encrypted schema, preserving 100% `.ofbak` and `.pwbackup` compatibility.
