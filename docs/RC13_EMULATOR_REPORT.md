# RC13 on the emulator

2027-01-02. Sample data only, no Google account on the device. **This is an emulator, not a phone.** Tests on a second physical phone remain NOT TESTED.

## Installed builds

| | Direct APK | Google Play build |
|---|---|---|
| Package | `com.aistudio.openfinance.k7m9xp` | The same |
| Version | `1.0.53-rc13`, code 2053 | The same |
| Code | `bba80bb` | `bba80bb` |
| SHA-256 | `93cec93cb5431538a7accc4d2672bd0b325ab6928707eff436b3323f367db083` | `5767c8a0f2f18ac936c3270553295ab9b30a356e3c05edf77d8d0ab971bb8ef6` |
| Certificate SHA-256 | `27089c67edce2a2687ac02c8824aa5891b54c369f45e02d7b4fb909a8dcbeaf9` | The same |

Device: Android 16 (API 36), `google/sdk_gphone64_x86_64/emu64xa:16/BE2A.250530.026.F3/13894323:userdebug/dev-keys`. The installed file was compared with the built file by checksum.

## Direct APK

| Check | Result | Evidence |
|---|---|---|
| Update from the released v1.0.52 | PASS | 60 records with 512 fields equal. One new default category |
| PIN and decoy PIN set before the update | PASS | Both still work |
| Wrong PIN | PASS | Refused, "4 attempts left" |
| Lock after 30 seconds without use | PASS | |
| Decoy session | PASS | Doesn't show the real figures |
| Fingerprint | PASS, simulated sensor | An unknown finger is refused, the enrolled one opens the app, "Use PIN" works, and the PIN still works after all fingers are removed |
| Restore, replace everything | PASS | 71 records, 1,113 fields equal, same PDF |
| Wrong passphrase | PASS | Refused |
| Six damaged, cut off, empty or too new files | PASS | All refused, records unchanged |
| App killed while restoring | PASS | The 71 old records stay, 1,113 fields equal |
| Backup with full storage | PASS | "Nothing was saved", records unchanged |
| RC13's own encrypted backup, app wiped, restored | PASS | 1,113 fields equal, same PDF |
| Deleted entry from v1.0.52: found | PASS | The released version deleted it itself. Nothing ticked beforehand |
| Question before restoring, cancel | PASS | Nothing restored |
| Restore, undo | PASS | In the ledger after the restore, gone after the undo. The balance comes from a bank message and stays |
| Crashes of the app | None seen | |

## Google Play build

| Check | Result | Evidence |
|---|---|---|
| Fresh installation | PASS | |
| SMS, phone and install permissions | PASS | None in the installed app |
| Backup of the direct app restored | PASS | 71 records, 1,113 fields equal |
| Pages for about, accounts, cards, sync, activity | PASS | No SMS or in-app update; updates lead to Google Play |

PIN, fingerprint, damaged files and recovery were not repeated on this build: NOT TESTED. Its code for them is the same.

## The three fixes

| Fix | On the device | Not reached |
|---|---|---|
| "Restore" stays a restore | PASS for the part that is reachable: after rotation, and after Android ended the app during Google's sign-in page, RC13 still knew the action and uploaded nothing. Both builds | The same with access **granted**: NOT TESTED on a device |
| Gmail without SMS access | Refused sign-in gives "Gmail not connected." | The new message itself: NOT TESTED on a device |
| Payslips that fail to download | Refused sign-in gives "Google Drive access wasn't granted." | The new message itself: NOT TESTED on a device |

The missing parts need a signed-in Google account. They pass only [against imitated answers](RC12_GOOGLE_LOCAL_TESTS.md).

## During the run

The emulator program reached its memory limit once and was stopped. Afterwards it came back in an old state with RC11 installed. That was noticed, the results from it were discarded, and the checks were repeated on a verified RC13. It is a fault of the emulator, not of the app.

## Release

**BLOCKED.** Live Google tests deferred, keystore backup pending, physical phone NOT TESTED.
