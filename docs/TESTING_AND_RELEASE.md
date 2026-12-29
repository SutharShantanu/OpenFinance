# OpenFinance — Testing, Build & Release Instructions

## Requirements

- **JDK:** 21
- **Android SDK:** `compileSdk = 37`, `targetSdk = 36`, `minSdk = 24`
- **Gradle:** Wrapper `./gradlew` (Gradle 9.3.1)

## Running Tests

### All Unit & Robolectric Tests
```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

### Targeted Sprint 0 Suites
```bash
# Financial ledger invariants & atomic rollback
./gradlew :app:testDebugUnitTest --tests 'com.example.domain.engine.LedgerInvariantsTest'

# .ofbak encryption, AAD tamper detection, DB integrity, 4-digit PIN lockout
./gradlew :app:testDebugUnitTest --tests 'com.example.core.security.OfbakAndSecurityTest'

# SMS parser adapters, OTP/promo rejection, duplicates, approval isolation
./gradlew :app:testDebugUnitTest --tests 'com.example.domain.sms.SmsAdapterPipelineTest'

# Transaction Engine, EPF/EPS v7, SMS pipeline, .ofbak UI & offline font checks
./gradlew :app:testDebugUnitTest --tests 'com.example.domain.engine.TransactionEngineSprint1Test'

# Sprint 3 Planning Engines (Budget, Goals, Recurring, Calendar, IOU)
./gradlew :app:testDebugUnitTest --tests 'com.example.domain.engine.Sprint3PlanningEngineTest'

# Accounts, Credit Cards & Loans engine + BigDecimal EMI + v8 backup round-trip
./gradlew :app:testDebugUnitTest --tests 'com.example.domain.engine.Sprint2AccountsCardsLoansTest'

# Room schema migration 1 -> 8 & encryption migrator
./gradlew :app:testDebugUnitTest --tests 'com.example.data.local.DatabaseMigrationTest'
```

### Android Instrumented Tests (requires connected device/emulator)
```bash
./gradlew :app:connectedDebugAndroidTest
```

## Building

### Debug APK
```bash
./gradlew :app:assembleDebug --no-daemon
# Output: app/build/outputs/apk/debug/app-debug.apk
```
Debug builds use `applicationIdSuffix = ".debug"` so they install alongside release builds.

### Release Build (R8 enabled)
```bash
KEYSTORE_PATH=/path/to/my-upload-key.jks \
STORE_PASSWORD=... \
KEY_PASSWORD=... \
VERSION_CODE=100 \
VERSION_NAME=1.0.100 \
./gradlew :app:assembleRelease :app:bundleRelease --no-daemon
```
R8 minification and resource shrinking are enabled for release builds. Keep rules live in `app/proguard-rules.pro`.

## CI Workflows

- `.github/workflows/android.yml` — runs unit tests, builds debug APK, publishes rolling nightly pre-release on `master`.
- `.github/workflows/release.yml` — publishes signed APK, AAB, and SHA-256 `checksums.txt`.

## Test Data Hygiene

Never commit real SMS messages, bank statements, payslips, account numbers, or API keys in test fixtures. Use synthetic values only.
