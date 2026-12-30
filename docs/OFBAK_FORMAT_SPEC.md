# OpenFinance — `.ofbak` Encrypted Backup Format Specification

## Binary Archive Layout

Every `.ofbak` file is a self-contained, device-independent encrypted archive:

```
Offset  Length    Field
------  --------  -------------------------------------------------------
0       4 bytes   ASCII Magic: "OFBK"
4       4 bytes   Header length N (big-endian signed 32-bit int, 1..16384)
8       N bytes   Canonical UTF-8 JSON OfbakHeader (also bound as GCM AAD)
8+N     M bytes   AES-256-GCM ciphertext + 16-byte (128-bit) auth tag
```

## Header Schema (`OfbakHeader`)

```json
{
  "magic": "OFBK",
  "formatVersion": 1,
  "payloadSchemaVersion": 3,
  "dbSchemaVersion": 9,
  "kdf": "PBKDF2WithHmacSHA256",
  "iterations": 600000,
  "saltBase64": "<16 random bytes, RFC 4648 Base64>",
  "nonceBase64": "<12 random bytes, RFC 4648 Base64>",
  "createdAtMillis": 1767000000000,
  "appVersion": "1.0"
}
```

## Cryptographic Guarantees

- **Cipher:** `AES/GCM/NoPadding` (256-bit key, 128-bit authentication tag).
- **KDF (locked v1.0 decision):** `PBKDF2WithHmacSHA256`.
- **Salt:** Fresh 16-byte `SecureRandom` value per archive.
- **Nonce:** Fresh 12-byte `SecureRandom` value per encryption operation.
- **Header Authentication (AAD):** The exact header JSON byte slice is fed into `cipher.updateAAD(headerBytes)` for both encryption and decryption. Modifying *any* header field (version, schema, KDF, iteration count, salt, nonce, timestamp) causes immediate `AEADBadTagException` rejection (`OfbakException.WrongPasswordOrTampered`).
- **Key Zeroization:** Derived key byte arrays are zeroed in `finally` blocks after cipher execution; `PBEKeySpec.clearPassword()` is always called.
- **Device Independence:** No Android Keystore key is involved; archives restore cleanly on any device running OpenFinance.
- **API Compatibility:** Uses pure-Kotlin RFC 4648 Base64 encoding/decoding so archives work identically on Android API 24+ and JVM unit tests.

## PBKDF2 Parameters & Benchmarking

| Parameter | Value | Notes |
|---|---|---|
| Algorithm | `PBKDF2WithHmacSHA256` | Locked v1.0 KDF |
| Default iterations | `600,000` | Matches OWASP 2023+ recommendation for PBKDF2-HMAC-SHA256 |
| Accepted decrypt range | `100,000` – `1,500,000` | Rejects dangerously weak or DoS-sized archives |
| Minimum password length | `8` characters | Enforced with confirmation check (`validatePasswordPair`) |

`OfbakArchiveManager.benchmarkKdf(sampleIterations, targetMillis)` measures real device derivation latency and recommends an iteration count targeting ~500 ms clamped inside `100,000..1,500,000`.

**Compatibility rule:** Never silently change the KDF algorithm or break decryption of existing `.ofbak` v1 archives or legacy `.pwbackup` v1/v2 JSON envelopes.

## Restore Safety Pipeline

1. **Header inspection:** Validate magic, format version, KDF id, iteration bounds, and `payloadSchemaVersion` (`<= MAX_SUPPORTED_PAYLOAD_SCHEMA_VERSION`). Unsupported future schemas fail cleanly with `OfbakException.UnsupportedSchema`.
2. **Authenticated decryption:** Verify password and GCM tag (including header AAD).
3. **Preview (`FinanceRepository.previewOfbakRestore`):** Returns exact record counts and conflicting local ID counts *without mutating the database*.
4. **Conflict resolution:**
   - **Merge mode** (default): keeps whichever record has higher `updatedAt` (tie-broken by `revision`), preserves tombstones (`isDeleted`).
   - **Replace mode:** clears and replaces all tables inside a single SQLite transaction.
5. **Interrupted restore recovery:** All database writes execute inside `database.withTransaction { ... }`. Any error (bad schema, malformed JSON, process death, disk error) rolls back atomically so pre-restore local data remains intact.
6. **External file preservation:** App reset/deletion never touches user-saved `.ofbak` archives stored outside app-private storage.

## Payload additions (Sprint 9)

- `attachments`: payslip PDFs and receipts as Base64. Receipts are decrypted from the Keystore before the archive is encrypted, so they restore on another phone, where they are encrypted again with that phone's key.
- `settings`: payee rules, insurance policies, tax inputs and balance times. No PINs, passphrases, tokens or API keys.
- `leftOut`: groups the user left out. If records are missing, `formatVersion` and `payloadSchemaVersion` are 4 instead of 3, so older app versions refuse the file, and Replace is refused.
- Default values are written out, so a timestamp equal to "now" can't be lost.

## UI

`Settings → Backup & data` creates, lists, checks and restores archives (`LocalBackups`, `ui/screens/data`). The rows in `Security & Backups` open the same pages. See [SPRINT09_DATA_REPORT.md](SPRINT09_DATA_REPORT.md).
