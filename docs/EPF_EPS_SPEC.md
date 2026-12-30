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
