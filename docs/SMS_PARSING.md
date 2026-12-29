# OpenFinance — SMS Transaction Parsing, Consent & Play Policy

## Status

SMS transaction parsing is a **mandatory v1.0 feature**, isolated strictly from the financial ledger.

## Architecture (`com.example.domain.sms`)

```
Untrusted SMS Input
   │
   ▼
SmsParserPipeline
   ├── Length & control-char sanitization (max 2000 chars)
   ├── Sender normalization & financial institution check (rejects +phone & -P promo)
   ├── Strict OTP exclusion ("otp", "one time password", "verification code", "do not share", ...)
   ├── Strict promotional exclusion ("apply now", "pre-approved", "smartemi", "voucher", ...)
   ├── Bank-specific adapter dispatch (BankSmsParserAdapter)
   │      ├── HdfcSmsAdapter ("hdfc")
   │      ├── IciciSmsAdapter ("icici")
   │      ├── SbiSmsAdapter ("sbi")
   │      ├── SbiCardSmsAdapter ("sbi_card")
   │      ├── AxisSmsAdapter ("axis")
   │      ├── KotakSmsAdapter ("kotak")
   │      ├── IdfcFirstSmsAdapter ("idfc_first")
   │      └── GenericBankSmsAdapter ("generic_fallback", capped < 90% confidence)
   ├── SHA-256 message fingerprint duplicate check (sender + normalized body + 5-min bucket)
   ├── Existing transaction overlap check (amount + direction + ±15 min + merchant/account hint)
   └── Confidence scoring (HIGH >= 90%, MEDIUM 70–89%, LOW < 70%)
   │
   ▼
SmsParseOutcome
   ├── Ignored(reason)
   ├── Duplicate(candidate, matchedId)
   └── Parsed(SmsReviewCandidate)  ──► Review queue (no raw body in toString())
   │
   ▼ (EXPLICIT user approval required: userApproved == true)
toApprovedTransaction() ──► LedgerValidator ──► FinanceRepository
```

## Security & Isolation Rules

1. SMS content is treated as **untrusted input**: control characters are stripped, message length is bounded, and raw SMS text is omitted from `SmsReviewCandidate.toString()`.
2. `SmsParserPipeline` has **zero dependency on Room, DAOs, or `FinanceRepository`**.
3. Calling `toApprovedTransaction(..., userApproved = false)` throws `IllegalArgumentException`.
4. Ambiguous transactions (confidence `< 90%`, missing category, duplicate match, or generic fallback adapter) always set `requiresManualReview = true`.
5. Decoy sessions strictly ignore incoming SMS broadcasts (`BankSmsReceiver`).

## Consent & Permission Handling

- `UserPreferences.smsConsentGranted` defaults to `false`.
- `MainActivity.onStart()` does **NOT** automatically launch the system `READ_SMS` / `RECEIVE_SMS` permission prompt.
- `Settings → Permissions → SMS (Consent required)` opens `SmsConsentDialog` explaining why access is requested, what data is processed on-device, OTP/promo exclusion, user-approval requirements, and manual-entry fallback. `READ_SMS` / `RECEIVE_SMS` is launched ONLY after explicit consent (`setSmsConsentGranted(true)`).
- `FinanceRepository.ingestRawTextDetection` routes `SMS_INBOX` and `SMS_PASTE` through `SmsParserPipeline` so OTPs/promos are rejected, raw SMS bodies are never persisted in `DetectionRecordEntity.notes`, and ambiguous transactions wait in the Review queue (`PENDING`) without auto-posting.
- States modeled in `SmsPermissionState`: `NOT_REQUESTED`, `CONSENT_DECLINED`, `PERMISSION_DENIED`, `PERMISSION_REVOKED`, `GRANTED`.
- Manual transaction entry and CSV/statement file import remain 100% usable when SMS permission is declined, denied, or revoked.

## Google Play `READ_SMS` Policy Compliance Note

Google Play restricts `READ_SMS`, `RECEIVE_SMS`, and `SEND_SMS` to approved core use cases (primarily default SMS/Phone handlers or narrow financial exceptions). **Approval is not guaranteed.**

Before any Google Play release:
1. Review current Google Play *SMS and Call Log Permissions* policy and complete the Permissions Declaration Form if submitting to Play.
2. Do not assume `READ_SMS` approval; verify whether a Play flavor should omit SMS permissions and rely on manual entry, CSV/PDF statement import, and optional Notification Listener access.
3. Current distribution ships signed APKs via GitHub Releases (see `README.md`) while preserving full manual-entry and file-import usability regardless of SMS permission state.
