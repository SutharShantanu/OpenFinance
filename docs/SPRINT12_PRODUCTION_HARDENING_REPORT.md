# Sprint 12: Production hardening and release certification

2026-12-31 and 2027-01-01. Branch `stitch_revamp`, starting from `1081267`.

## Release decision: BLOCKED

Nothing tested is failing. The release is blocked because Google Drive with a real account was not tested, the signing key needs a decision by the owner, and a restore on a second physical phone is still open. Details are in [Open gates](#open-gates).

## Artifact

| | |
|---|---|
| File | Minified release build, `1.0.53-rc3`, version code 2053, built locally, not published |
| Size, SHA-256 | 22,432,417 bytes, `c92e6c603fa3146a88ad11c7c2f1e2f468022d8f08bc5451ed6c06a0886f9e19` |
| Signing | APK Signature Scheme v2. Certificate SHA-256 `27089c67edce2a2687ac02c8824aa5891b54c369f45e02d7b4fb909a8dcbeaf9`, the same as the released v1.0.52 |
| Debuggable | No |
| SQLCipher | Native library present for arm64-v8a, armeabi-v7a, x86 and x86_64; aligned for 16 KB pages |
| Tests | 365 of 365 |
| Lint | 0 errors, 106 warnings, 14 hints |

RC1, RC2 and RC3 are builds of this sprint. RC2 added a message for phones without a file picker and dropped a file name from a log line. RC3 added names for screen readers. The critical checks were repeated on RC3; where a check ran on an earlier one, the table says so.

Environment: Android 16 emulators with sample data. "Second device" is another emulator with its own storage and Keystore. The owner's phone was not used.

## Problems found and fixed

| Severity | Problem | Fix |
|---|---|---|
| Critical | **A decoy session showed the real figures.** If the real session had been opened before in the same process, Insights, Planning and other pages kept showing its records after the decoy PIN. Reproduced on the Sprint 11 build: net worth ₹2,16,284.73 instead of −₹57,715.27. The Sprint 11 check missed it because it restarted the app in between | The two sessions have separate view models and page states |
| Critical | A decoy session could read payslips from Drive, the EPFO passbook, PF messages and card statements of the real one, and importing a passbook there replaced the real one | Files and messages outside the database are not read or written in a decoy session |
| High | The app never locked while it lay open on screen | See below |
| High | If the database key or file could not be read, the app crashed at every start, and nothing told the user what to do | A page explains the cause. The file is not deleted. The user can try again, or set the file aside and restore a backup |
| Medium | A new database key was used even if storing it had failed, which would have made the records unreadable after a restart | The database is not created then |
| Medium | Two weekly backup reminders could come a few days apart. They were counted in fixed calendar weeks | At least a week lies between two reminders, unless a backup was made since |
| Medium | The app crashed on a phone whose file picker is missing or turned off | It says which app is needed |
| Low | The file name of an e-mailed statement, which can contain card digits, was written to the log | Removed |
| Low | Screen readers announced switches as "On" and search fields as "Edit box" without a name | They have names |
| Low | One test used the year of the day it ran and failed from 1 January 2027 | It uses the year of its own data. The assertion is unchanged |

### Lock without use

The time chosen under Automatic lock now also counts while the app is open. "Immediately" means 30 seconds there. A message appears 10 seconds before, above dialogs too.

Touches, keys, typing on the on-screen keyboard and moving with a screen reader count as use, in dialogs and sheets as well. Incoming messages, syncs and rotation do not. The time on screen and the time away are added together. A backup, restore, import or deletion the user is waiting for is not interrupted.

## Gates

Status: PASS, FAIL, BLOCKED, NOT TESTED, NOT APPLICABLE.

| Gate | Status | Test | Build |
|---|---|---|---|
| **Security** | | | |
| Locks without use | PASS | Untouched for 32 s with a 30 s setting; open at 17 s | RC3, debug |
| Dialog open | PASS | Locks after 33 s and closes it; stays open while only typing (42 s). Tapping (39 s) on the debug build | RC3, debug |
| Background work | PASS | Three bank messages arrived; still locked in time | Debug |
| Rotation | PASS | Was found to restart the time and fixed. Turned twice without a touch: locks after 33 s | RC3 |
| Screen off | PASS | 18 s idle and 13 s dark locks. 10 s and 5 s does not, on the debug build | RC3, debug |
| Screen reader | PASS | 34 steps in about 40 s keep it open | Debug |
| Fingerprint | PASS | Unlocks; locks again 33 s later | RC2 |
| Decoy isolation | PASS | Real, decoy, real in one process, with net worth compared each time | RC2, debug |
| Process ended, wrong PIN, lockout | PASS | Sprint 11, and wrong PIN again after the upgrade | Debug, RC1 |
| PIN, names or amounts in log lines | PASS | All log calls reviewed | Source |
| Screenshots blocked while locked | PASS | Screen captures are black | RC1 |
| **Database** | | | |
| Really encrypted | PASS | File header is random; no file of the app contains a payee, account digits, a PIN or the SQLite header | RC1 |
| Key | PASS | 32 random bytes, stored only wrapped by the Android Keystore | RC1, source |
| Wrong key | PASS | Explained; file unchanged (same MD5) | RC1 |
| Damaged file | PASS | Explained; file unchanged | RC1 |
| Setting the file aside | PASS | With a broken key: the old file is kept, the app opens empty, and a backup restores all 71 records into it | RC3 |
| **Upgrade** | | | |
| v1.0.52 to this build, database 6 to 11 | PASS | 60 records, 512 fields: none missing, none changed. PIN and decoy PIN work, same net worth | RC3 |
| 1.0.53-rc, database 9 to 11 | PASS | Sprint 9 result, not repeated | Earlier build |
| Fingerprint setting, Gmail and Splitup connections after the upgrade | NOT TESTED | | |
| **Backup** | | | |
| Create, read back, compare | PASS | 71 records of all 18 kinds, 2 documents | RC3 |
| Wrong passphrase | PASS | Refused, nothing changed | RC1 |
| Altered file | PASS | Refused | RC3 |
| Empty, truncated, altered end, unknown version | PASS | Refused, nothing changed. An unknown container version is called damaged instead of newer | RC1 |
| Wiped app, then restore | PASS | 1,113 fields equal; payslip PDF has the same MD5; insurance policy and payee rule present | RC3, RC1 |
| Merge | PASS | A record made after the backup stays; nothing else changes | RC1 |
| Undo | PASS | 1,124 fields as before the restore | RC1 |
| Restore ended by force | PASS | Three points inside the write: the old 71 records are complete. After it: all 8,071 new ones | RC1 |
| Backup ended by force | PASS | Not listed as a backup. The file stays behind in the app's storage | RC1 |
| Storage full | PASS | Backup and restore both refuse; records unchanged | RC1 |
| File picker cancelled | PASS | Nothing happens | RC1 |
| Folder access withdrawn in Android | PASS | Named on the page with a way to fix it | RC1 |
| Second device | PASS | 1,113 fields equal, same PDF. Another emulator, not another phone | RC1 |
| Second physical phone | NOT TESTED | | |
| **Reminders** | | | |
| One week apart | PASS | Checked on days 0, 1, 3, 6, 7, 8, 13 and 14: posted on 0, 7 and 14 | RC1 |
| Restart, time zone, refused permission, hidden amounts, duplicates | PASS | Sprint 11, not repeated | Debug |
| Backup made before the reminder | PASS | Unit test | Unit test |
| **Integrations** | | | |
| Google Drive payslips and backup, Gmail | BLOCKED | Needs the owner to sign in with a real Google account on a test device | |
| **Accessibility** | | | |
| TalkBack | NOT TESTED on every screen | Walked with speech: 14 screens in Sprint 11, 14 more now: Home, Activity, Planning, Settings, accounts, salary, create backup, select backup, passphrase, insurance, appearance, reminders, automatic sync, permissions. Not by a person who uses it daily | RC2, RC3 |
| Keyboard, tablet, 175% text | NOT TESTED on every screen | As listed in the Sprint 10 and 11 reports | Debug |
| **Release** | | | |
| Minified build starts, all tabs, no crash | PASS | | RC2, RC3 |
| Signature fits v1.0.52 | PASS | Installed over it | RC3 |
| Signing key fit for a public release | BLOCKED | See below | |

Record comparisons read every field of a JSON export made before and after, except the time of the last change and the revision. In the last run nine creation times differed from an older export, because the test file has none and the app sets them when it is loaded. They were older than the backup, so the restore kept them.

## Open gates

1. **Signing key.** The release is signed with a key named "Android Debug", kept outside Git. (Corrected in Sprint 12.1: it is not in the project folder. See [the audit](SPRINT12_1_RELEASE_BLOCKER_CLOSURE.md#a-signing-audit).) v1.0.52 uses it too. Keeping it lets users update. Changing it means that Android refuses the update unless the key is rotated, and the Google sign-in registration has to change. Debug keys normally have a well-known password, so the file itself is the only protection. The owner should decide, and keep a copy of the key in a safe place either way: without it no installed app can be updated. No key was created or changed.
2. **Google Drive and Gmail** with a real account.
3. **A second physical phone** for the restore.
4. **TalkBack, keyboard and tablet** on the remaining screens.

## Lint

| Group | Count | Assessment |
|---|---:|---|
| Newer versions of libraries and tools, target version | 43 | Not changed right before a release; plan after it |
| Kotlin and Compose style, parameter order, boxed state | 45 | Maintainability |
| Attributes that older Android versions ignore | 10 | Harmless |
| Unused colours, launcher icon shape, label | 12 | Harmless |
| `TrustAllX509TrustManager` in BouncyCastle | 3 | Library code for its own network protocols. The app does not use them; its connections use Android's check, and plain HTTP is allowed for this phone only |
| `commit` for the database key | 2 | On purpose: the key has to be stored before it is used |
| Older EXIF class, free space estimate, screen width | 5 | Works; can be improved |


## Known limits

- Payslip PDFs are in private app storage without extra encryption. The app says so correctly. Receipts are encrypted.
- A backup stopped by force leaves an unlisted file in app storage.
- Menus that open from a field count as use when they open or close, not while a finger moves in them.

## Preserved

No screen, setting or integration was removed. Database schema 11, no migration. Backup format unchanged. Ten tests were added, none removed.

## Screen decisions

- `add_edit_reminder` is deferred beyond v1.0.
- `select_import_file` is not applicable: Android's file picker does it. Access to all files is not requested.

The matrix counts 197 verified, 1 partial and 6 not applicable.
