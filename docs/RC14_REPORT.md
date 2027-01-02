# RC14: build and emulator checks

2027-01-03. Sample data only, no Google account on the device. **This is an emulator, not a phone.**

## Builds

| | Direct APK | Google Play build |
|---|---|---|
| Package | `com.aistudio.openfinance.k7m9xp` | The same |
| Version | `1.0.53-rc14`, code 2054 | The same |
| Code | `0c9887c` | `0c9887c` |
| Size | 22,448,801 bytes | 22,415,829 bytes |
| SHA-256 | `fac7083a3705a614d4ae8bf29f1731978a32a2b965504a4f67d23adbcecc4bb2` | `6487295782ef2010f3951971f77dce168273c5abf475722ffd2f5ad8186504fc` |
| Certificate SHA-256 | `27089c67edce2a2687ac02c8824aa5891b54c369f45e02d7b4fb909a8dcbeaf9`, as RC13 and v1.0.52 | The same |

Device: Android 16 (API 36), `BE2A.250530.026.F3`. Installed files were compared with the built files by checksum.

## What changed since RC13

1. Home shows how much of the debt savings cover, what is left after all debt, and the "Includes Splitup" note again.
2. These figures, the balance widget and the health score count money lent and borrowed per person, as net worth does. A repayment on someone's IOU no longer lowers other money borrowed, which also corrects net worth. Kept by decision of the owner.
3. The passphrase form for Google Drive and for legacy `.pwbackup` files follows the design. A new passphrase needs 8 characters instead of 6; a wrong one can be tried again without a new download.
4. One sentence in Connected apps names the right place for Splitup balances.

Encryption, key derivation, file formats and merging are unchanged. No file under `platform/backup`, `core/security` or `data` differs from RC13.

## Automatic checks

| Check | Result |
|---|---|
| 405 tests, 5 of them new | PASS |
| Lint | PASS, 0 errors, 107 warnings |
| Google Play build without SMS access and updater | PASS |
| Signing key file unchanged | PASS, size, rights and time |

## Direct APK on the emulator

| Check | Result | Evidence |
|---|---|---|
| Update from v1.0.52 | PASS | 60 records, 512 fields equal; one new default category |
| Home figures against v1.0.52 | PASS | Both say 92% and -₹57.7K for the same data |
| Money lent to a person | PASS | 2,50,000 lent raises net worth and savings by the same amount |
| Hidden amounts | PASS | No amount, percentage or bar |
| Light and dark theme | PASS | Home in both, form in light |
| Form in dark theme and at 200% text | PASS in pictures made by the tests, NOT TESTED on the device | |
| "Includes Splitup" on the device | NOT TESTED | Needs a Splitup account. PASS in tests from stored balances |
| PIN, wrong PIN, 30 second lock, decoy | PASS | The decoy shows its own figures |
| Passphrase form: too short, not the same, saved | PASS | |
| Automatic backup with a passphrase from that form | PASS | 71 records, and the file opens with it |
| "Back up now" | PASS up to Google's sign-in page | |
| Restore stays a restore after rotation and after the app is ended | PASS | Nothing uploaded |
| Restore of an older backup | PASS | 71 records, 1,113 fields equal |
| RC14's own backup, app wiped, restored | PASS | 1,113 fields equal |
| Wrong passphrase, six damaged files | PASS | All refused, 71 records stay |
| App killed while restoring | PASS | The 71 old records stay, 1,113 fields equal |
| **Power cut seconds after a restore** | **FAIL** | See below |
| App crashes | None seen | |
| Fingerprint, full storage, removed entries | NOT TESTED on RC14 | PASS on RC13, same code |

## Google Play build on the emulator

| Check | Result |
|---|---|
| Fresh installation, no SMS, phone or install permission | PASS |
| Backup of the direct app restored | PASS, 1,113 fields equal |
| Home figures, passphrase form | PASS |
| Updates lead to Google Play | PASS |
| PIN, damaged files, app killed while restoring | NOT TESTED, same code |

## Google

| Check | Result |
|---|---|
| Drive backup and restore against imitated answers, also with an older 6-character passphrase | PASS |
| The same with a real account | BLOCKED, no test account |

## Found: a power cut right after a restore loses it

The app said "71 records restored". About 8 seconds later the emulator's power was cut. After the start the app was empty, and the payslip and the receipt had 0 bytes.

- **Cause:** the app doesn't make Android write these files to storage at once, and the database behaved the same way. Android does it by itself a little later.
- **When it matters:** the battery fails, or the phone crashes, within seconds of a restore. Ending the app does no harm.
- **Loss:** the backup file itself stays and can be restored again. With "Replace", documents already on the phone could be affected too; that was not tested.
- **Not new:** this code is the same in RC13. The cut was made once on purpose, and once by accident when the computer restarted.
- **Not fixed here**, because RC14 was limited to two corrections.

## During the run

The computer restarted once. Results from before it were kept only where they had been read already. Afterwards the restore, the damaged files and the comparison were repeated from the start.

## Release

**BLOCKED.** Keystore backup pending, live Google tests blocked, physical phone NOT TESTED, and a decision is needed on the power cut.
