# OpenFinance — EPF & EPS Specification

**Applies to:** `EpfEpsEngine.kt`, `EpfContributionEntity` (Room v9), `EpfoPassbookParser.kt`, `EpfoSms.kt`, `EpfEpsManagementTab`

## 1. Strict Three-Bucket Separation
OpenFinance maintains three separate statutory retirement buckets and **never** merges EPS into EPF:
1. **Employee EPF (`employeeEpfPaise`):** Deducted from gross salary; accrues into employee share of withdrawable EPF corpus.
2. **Employer EPF (`employerEpfPaise`):** Non-cash employer contribution; accrues into employer share of withdrawable EPF corpus.
3. **EPS Pension (`epsPaise`):** Non-cash employer pension contribution; tracked strictly separately (never added to `totalEpfOnlyPaise`).

## 2. Financial & Honesty Invariants
- Employer EPF and EPS are **never** counted as bank cash income or double-counted into net worth.
- Missing contribution months are flagged explicitly rather than backfilled with fabricated values.
- Balances and interest rates are **never** invented; estimated entries must set `isEstimated = true` and are labeled `ESTIMATED` in UI and annual summaries.
- Manual corrections record an explanation in `auditNote`.
- Privacy: UAN, Member ID, Member Name, and Date of Birth are never persisted by `EpfoPassbookParser`. `hideBalances` masking applies across all EPF/EPS surfaces including `PfPanel`.

## Opening balance, UAN digits and yearly totals

- The opening balance is a starting point with a date. It is never a contribution and never part of yearly totals.
- EPF balance = opening balance + employee and employer EPF from the opening month on − withdrawals from that day on. EPS and interest are not included.
- Recorded months before the opening month stay in the history and count as already inside the opening balance.
- Without an opening balance no balance is shown.
- Only the last four UAN digits can be stored. They are shown as `•••• •••• ••42`, never put back on screen, never logged, left out of plain JSON exports and the sync outbox, and never used to unlock anything.
- Yearly totals run from 1 April to 31 March. A month is reported as missing only between the first recorded month and last month.

## Net worth

The EPF balance from the PF page is the only provident fund figure in net worth, reports and the asset breakdown. While it exists, EPF entries under Investments are kept, shown and editable, but not added. PPF is separate and still counts. Without a PF page balance, the Investments entry counts as before. `InvestmentEngine.forNetWorth` makes the substitution, in one place.
