# OpenFinance — Security Architecture & Four-Digit App Lock Specification

## Core Security Principles

1. **Key Separation:**
   - **Database key:** 32-byte random CSPRNG secret wrapped by Android Keystore AES-256-GCM (`DatabaseKeyManager`).
   - **Backup key:** Derived per archive from user password via `PBKDF2-HMAC-SHA256` with unique 16-byte random salt (`OfbakArchiveManager`). Completely device-independent.
   - **App Lock PIN:** Never used directly as a database encryption key or backup encryption key.
2. **Fail-Closed Secrets:** All Keystore-backed writes (`DatabaseKeyManager`, AI keys, statement identity, MCP tokens) throw rather than falling back to plaintext storage when Android Keystore is unavailable.
3. **No Cloud Leakage:** `android:allowBackup="false"`, full exclusion rules in `backup_rules.xml` and `data_extraction_rules.xml`.
4. **Network Security:** `network_security_config.xml` enforces HTTPS (`cleartextTrafficPermitted="false"`), allowing loopback only (`localhost`, `127.0.0.1`, `10.0.2.2`) for local testing/MCP.
5. **Sensitive Screen Protection:** `FLAG_SECURE` prevents screenshots, screen recording, and recents thumbnails when screenshot blocking is enabled (defaults ON whenever App Lock is enabled).
6. **External Backups Preserved:** Deleting app data or resetting records never deletes user-saved external `.ofbak` files.

## Four-Digit App Lock Specification

- **Length:** Exactly 4 numeric digits (`PIN_LENGTH = 4`).
- **Hashing:** `PinHasher` uses **PBKDF2-HMAC-SHA256** (`210,000` iterations, unique 16-byte CSPRNG salt, 256-bit output), stored as:
  `pbkdf2_sha256$<iterations>$<saltBase64>$<hashBase64>`
- **Constant-Time Verification:** `MessageDigest.isEqual(...)` prevents timing side channels.
- **Legacy Upgrade:** Older SHA-256 hashes verify once and immediately upgrade to PBKDF2-HMAC-SHA256 in place.
- **Progressive Lockout (Tamper-Resistant):**
  - Free attempts: `5` (`PinHasher.MAX_ATTEMPTS`)
  - Attempt 5: `30s` lock
  - Attempt 6+: doubles per failure (`60s`, `120s`, `240s`, `480s`) capped at `15 minutes`
  - Uses **monotonic `SystemClock.elapsedRealtime()` + `Settings.Global.BOOT_COUNT`** within the same boot to resist wall-clock rollback attacks, falling back to wall clock only across reboots.
- **Decoy PIN (Optional):** Distinct 4-digit PIN opening an isolated transient in-memory database and decoy DataStore. Rejects equality with the primary PIN.
- **Biometric Unlock (Optional):** Android `BiometricPrompt` (API 28+) gated by explicit Settings opt-in; errors fail closed leaving PIN entry active.
- **Lifecycle Auto-Lock:** `MainActivity` tracks `onStop()` elapsed time (ignoring configuration changes) and re-locks automatically after `APP_LOCK_GRACE_MS` (`30s`) in background.
- **Fail-Closed PIN Recovery:** "Forgot PIN?" **never** silently removes the PIN or opens the database. On API 29+, it requires Android device credential verification (`BIOMETRIC_STRONG | DEVICE_CREDENTIAL`). On older APIs or if unavailable, recovery instructs clearing app storage and restoring from a saved `.ofbak` backup.
- **Accessibility:** `PinBoxes` wraps `BasicTextField` over the system numeric password keyboard with `LiveRegionMode.Assertive` error announcements, `>= 48dp` interactive targets, and haptic feedback.
