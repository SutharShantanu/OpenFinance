# OpenFinance — Financial Intelligence Specification

**Applies to:** `FinancialIntelligenceEngine.kt`, `AnalyticsEngine.kt`, `ReportEngine.kt`, `InsightsViewModel.kt`, `InsightsScreen.kt`

## 1. Single Source of Truth (Zero Duplicate Math)
- `FinancialIntelligenceEngine` builds exclusively on top of `AccountingEngine`, `AnalyticsEngine`, `InvestmentEngine`, and `LoanEmiCalculator`.
- All new ratio/interest/trend calculations use integer paise (`Long`) and `BigDecimal` `HALF_UP` rounding (`bps`).

## 2. Trustworthiness Guarantees
1. **Honest Financial Health Scoring:** `AnalyticsEngine.evaluateFinancialHealth` returns `hasSufficientData = false`, `overallScore = 0`, and `gradeLabel = "Insufficient data"` when no accounts, transactions, cards, loans, or salary records exist (eliminates empty-dataset false-positive `"Strong"` scores).
2. **Honest Net Worth History:** `AnalyticsEngine.netWorthHistory` incorporates real `investments`, `personDebts`, and `splitup` totals via `InvestmentEngine.computeNetWorthBreakdown` and removes the previously synthetic `emi / 2L` principal-burn estimate.
3. **Unusual Spending Alerts:** Fires ONLY when `baselineMonths >= 2`, `current >= 150%` of trailing 3-month average, and `excess >= Rs. 1,000` (`100_000L` paise). Always attaches an explanation and respects `hideBalances` masking.
4. **Virtual Savings Goals:** Reported explicitly as virtual allocations within existing bank cash — never added to net worth assets.
5. **Data Quality Notes:** Surfaces limited history, missing income baseline, empty datasets, and virtual-goal non-double-counting notes directly inside `Insights → Overview`.

## 3. Date-Range Reports & RFC 4180 CSV Export
- `ReportEngine.buildDateRangeReport(startMillis, endMillis, ...)` rejects inverted ranges, excludes `TRANSFER` transactions from income/expense, nets `REFUND`s against expenses, and supports split allocations.
- `ReportEngine.exportDateRangeCsv(...)` formats exact integer paise (`"500.00"`) with proper RFC 4180 quoting/escaping for commas, quotes, and newlines.
