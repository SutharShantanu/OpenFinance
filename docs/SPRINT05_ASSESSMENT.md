# OpenFinance — Sprint 5 Assessment (Insights & Financial Intelligence Engine)

**Date:** 2026-12-30  
**Branch:** `stitch_revamp`  
**Baseline:** Room v9 (SQLCipher), `220/220` passing unit tests, live-verified on Nothing A009P (Android 17.0).

## 1. Existing Insights Architecture Found
- `AnalyticsEngine.kt` — daily spending, category breakdown (split + refund aware), payment method breakdown, multi-month cash flow trend, net worth history, 3-month cash flow forecast, objective financial health scoring.
- `ReportEngine.kt` — `buildMonthlyReport`, `buildYearInReview`, top merchants.
- `PdfReportGenerator.kt` — on-device PDFBox vector report generation (monthly & annual PDFs).
- `InsightsViewModel.kt`, `InsightsScreen.kt`, `InsightsInvestmentsAndTax.kt`, `InsightsCareerTab.kt`, `AiChatSheet.kt` — complete existing UI (Overview, Categories, Net Worth, Tax, Career, Health, Investments, AI Chat).

## 2. Trustworthiness Defects Identified & Fixed in Sprint 5
1. **Misleading Financial Health Score on Empty Datasets (`AnalyticsEngine.evaluateFinancialHealth`):**
   - Previously scored empty datasets (~0 accounts, 0 transactions, 0 salary, 0 debt) at ~80/100 `"Strong"` because neutral empty branches returned 95–100.
   - **Fix:** Added `hasSufficientData: Boolean` flag; empty datasets return `overallScore = 0`, `gradeLabel = "Insufficient data"`.
2. **Incomplete / Synthetic Net Worth History (`AnalyticsEngine.netWorthHistory`):**
   - Previously fabricated a `monthlyPrincipalBurn = emi / 2L` assumption and omitted investments (`FD`, `EPF`, `PPF`, `NPS`, `MF`) and receivables/payables (`person_debts`, `SplitupTotals`).
   - **Fix:** Uses real `InvestmentEngine.computeNetWorthBreakdown` baseline (backward-compatible default args) and removes the fabricated `emi / 2L` adjustment, reconstructing strictly from confirmed cash-flow savings while flagging history assumptions honestly.
3. **Missing Cross-Module Intelligence Signals:**
   - Added `FinancialIntelligenceEngine.kt` (wrapping existing engines, zero duplicate ledger math) for MoM category deltas, merchant spend trends, unusual spending spikes (`>= 1.5x` 3-month avg, `>= ₹1,000` delta, `>= 2` baseline months), consolidated debt intelligence (utilization bps, EMI burden, interest estimate), income & virtual-goal savings intelligence, and transparent `dataQualityNotes`.
4. **Missing Date-Range Report & CSV Export:**
   - Added `ReportEngine.buildDateRangeReport` and `ReportEngine.exportDateRangeCsv` (paise-exact, RFC 4180 escaped).

## 3. Sprint 4 Polish Gaps Closed Alongside Sprint 5
- **Reconciliation text truncation:** Added `supportingMaxLines: Int = 2` param to `ExpressiveSegmentedItem`; `ReconciliationTab` uses `supportingMaxLines = 6` so discrepancy explanations never truncate.
- **Password-protected local PDF unlock flow:** Added inline in-memory password unlock retry inside `PayslipReviewDialog` (password is never persisted or logged).
- **Dynamic Salary Component Editor:** Added `SalaryComponentsDialog` wired to `"Components"` action on salary revision cards, powered by `SalaryEngine.computeStructureBreakdown` and `componentsJson`.
- **Dark-mode verification:** Covered on Nothing A009P during Sprint 5 live-device testing.
