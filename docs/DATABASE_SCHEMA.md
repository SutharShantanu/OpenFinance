# OpenFinance — Database Schema & Encryption Specification

## Overview

- **Engine:** Room `2.7.0` backed by SQLCipher (`net.zetetic:sqlcipher-android:4.21.0`)
- **Database file:** `openfinance_finance.db`
- **Current schema version:** `9`
- **Exported schemas:** `app/schemas/com.example.data.local.OpenFinanceDatabase/{3,4,5,6,7,8,9}.json`
- **Decoy workspace:** Separate transient in-memory Room instance (`OpenFinanceDatabase.buildInMemory`) — never touches disk.

## Key Management

`DatabaseKeyManager` generates a 32-byte cryptographically secure random passphrase once via `SecureRandom`, wraps it with an AES-256-GCM key stored in the **Android Keystore** (`openfinance_aes_gcm_key_v1`), and saves only the wrapped ciphertext in private `SharedPreferences`.

- No database key is ever hardcoded in source code or stored in plaintext preferences.
- If the Android Keystore is unavailable or the wrapped key is missing for an existing encrypted database, initialization **fails closed** by throwing `IllegalStateException`.

## Tables (20)

| Table | Purpose | Key Indices |
|---|---|---|
| `accounts` | Bank accounts, cash wallets, opening balance, reconciliation offset | PK `id` |
| `categories` | Hierarchical income/expense/transfer/lending categories | PK `id` |
| `transactions` | Core financial ledger (paise amounts, type, source, status, payment links) | `paymentTarget`, `accountId`, `categoryId`, `creditCardId`, `timestampMillis`, `isDeleted` |
| `transaction_splits` | Multi-category allocations per transaction | `transactionId` |
| `credit_cards` | Card limits, billing/due days, statement balances | PK `id` |
| `loans` | Principal, rate (bps), tenure, EMI, verified balance | PK `id` |
| `salary_records` | Gross, deductions, net in-hand, legacy `pfContributionPaise`, v7 `employeeEpfPaise`, `employerEpfPaise`, `epsPaise`, **v9 `effectiveToMillis`, `payFrequency`, `payDayOfMonth`, `isArchived`, `componentsJson`** | PK `id` |
| `income_sources` | Unified salary & non-salary income streams (expected amount, frequency, archival) | PK `id` |
| `income_entries` | Expected vs received income per period (partial/overdue/receipt linking) | `sourceId` |
| `payslip_records` | Local SAF/Drive/manual payslip metadata & user-reviewed figures | `monthKey` |
| `epf_contributions` | Monthly statutory Employee EPF, Employer EPF, and EPS with audit trail | `monthKey` |
| `budgets` | Monthly category/overall spending limits & rollover | PK `id` |
| `savings_goals` | Virtual savings targets (not additional assets) | PK `id` |
| `goal_contributions` | Allocation history per savings goal | `goalId` |
| `recurring_payments` | Scheduled bills/subscriptions (non-posting until paid) | PK `id` |
| `detection_records` | Staging/review queue for SMS/notification/CSV detections | PK `id` |
| `investments` | FD, EPF, PPF, NPS, MF, stocks | PK `id` |
| `person_debts` | Peer lending/borrowing tracker | PK `id` |
| `sync_outbox` | Local revision log for future sync | PK `id` |
| `pf_accounts` | Optional PF opening balance and last four UAN digits (one row) | PK `id` |

## Migration History

- **1 → 2:** Added `parentId`, `accountingRole`, `sortOrder`, `isArchived` to `categories`.
- **2 → 3:** Added `lastStatementMillis` to `credit_cards`.
- **3 → 4:** Added `interestRateBps` to `accounts`; `tagsCsv` & `warrantyUntilMillis` to `transactions`; created `transaction_splits`, `investments`, `person_debts`.
- **4 → 5:** Added `paymentTarget` & `paymentInstallment` to `transactions`; `verifiedAsOfMillis` to `loans`; migrated legacy payment notes.
- **5 → 6:** Added performance indices on `transactions`, `transaction_splits`, `goal_contributions`.
- **6 → 7:** Added `employeeEpfPaise`, `employerEpfPaise`, and `epsPaise` (`INTEGER NOT NULL DEFAULT 0`) to `salary_records`; backfilled `employeeEpfPaise` from legacy `pfContributionPaise` where present.
- **7 → 8:** Added `isArchived` (`INTEGER NOT NULL DEFAULT 0`) to `credit_cards` and `status` (`TEXT NOT NULL DEFAULT 'ACTIVE'`) to `loans`.
- **8 → 9:** Added `effectiveToMillis`, `payFrequency`, `payDayOfMonth`, `isArchived`, `componentsJson` to `salary_records`; created `income_sources`, `income_entries`, `payslip_records`, and `epf_contributions` with indices on `sourceId` and `monthKey`.

- **9 → 10:** Created `pf_accounts` and repaired income categories.

- New table `pf_accounts` (one row): employer, optional last four UAN digits, optional opening EPF balance and its date.
- Income categories: `cat_other_income` is added when old entries use it, and `cat_refunds` becomes `cat_refund`. Existing income entries keep their amounts, dates and versions.

- **10 → 11:** Added `paidInSameMonth` (`INTEGER NOT NULL DEFAULT 0`) to `salary_records`.

`DatabaseMigrationTest` fills every table of an exact v9 database and compares each row after the upgrade.

## Plaintext-to-Encrypted Migration

`DatabaseEncryptionMigrator` performs a crash-recoverable one-time upgrade from legacy unencrypted SQLite files:
1. Detects SQLite plaintext header (`SQLite format 3\0`).
2. Copies all rows into `.encrypted_tmp` using SQLCipher and runs all Room migrations.
3. Verifies exact row counts per table before swapping.
4. Swaps via `.plaintext` sidecar so crashes at any step recover the original database safely on next launch.

## Integrity Checking & Recovery

`DatabaseIntegrityChecker.check(db)` runs `PRAGMA integrity_check` and verifies all 15 required tables exist, returning:
- `DatabaseHealthStatus.Healthy(tableCount, schemaVersion)`
- `DatabaseHealthStatus.Corrupted(details)`
- `DatabaseHealthStatus.Unavailable(reason, cause)`

It never mutates or deletes user data automatically.
